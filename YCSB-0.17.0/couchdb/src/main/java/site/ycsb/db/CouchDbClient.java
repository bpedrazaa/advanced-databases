package site.ycsb.db;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import java.net.URLEncoder;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.Vector;

import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;

import site.ycsb.ByteIterator;
import site.ycsb.DB;
import site.ycsb.DBException;
import site.ycsb.Status;

import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.entity.ContentType;
import org.apache.http.entity.StringEntity;
import org.apache.http.util.EntityUtils;

import com.fasterxml.jackson.databind.ObjectMapper;

import org.apache.http.client.methods.HttpGet;

/**
 * YCSB client for Apache CouchDB.
 */
public class CouchDbClient extends DB {

  private String username;
  private String password;

  private CloseableHttpClient httpClient;
  private ObjectMapper objectMapper;
  private String couchDbUrl;
  private String database;

  @Override
  public void init() throws DBException {
    Properties properties = getProperties();

    // These properties can be changed before the execution.
    couchDbUrl = properties.getProperty(
        "couchdb.url", "http://localhost:5984");

    database = properties.getProperty(
        "couchdb.database", "ycsb");

    username = properties.getProperty(
        "couchdb.username", "admin");

    password = properties.getProperty(
        "couchdb.password", "admin");

    httpClient = HttpClients.createDefault();

    objectMapper = new ObjectMapper();
  }

  @Override
  public void cleanup() throws DBException {
    if (httpClient != null) {
      try {
        httpClient.close();
      } catch (IOException e) {
        throw new DBException(e);
      }
    }
  }

  @Override
  public Status read(
      String table,
      String key,
      Set<String> fields,
      Map<String, ByteIterator> result) {

    try {
      String url = couchDbUrl + "/" + database + "/" + key;

      HttpGet request = new HttpGet(url);

      String credentials = username + ":" + password;

      String encodedCredentials = Base64.getEncoder().encodeToString(
          credentials.getBytes(StandardCharsets.UTF_8));

      request.setHeader(
          "Authorization",
          "Basic " + encodedCredentials);

      try (CloseableHttpResponse response = httpClient.execute(request)) {

        int statusCode = response.getStatusLine().getStatusCode();

        if (statusCode == 404) {
          EntityUtils.consume(response.getEntity());
          return Status.NOT_FOUND;
        }

        if (statusCode != 200) {
          EntityUtils.consume(response.getEntity());
          return Status.ERROR;
        }

        String json = EntityUtils.toString(response.getEntity());

        Map<String, Object> document = objectMapper.readValue(json, Map.class);

        for (Map.Entry<String, Object> entry : document.entrySet()) {

          String field = entry.getKey();

          if (field.equals("_id") || field.equals("_rev")) {
            continue;
          }

          if (fields == null || fields.contains(field)) {
            result.put(
                field,
                new site.ycsb.StringByteIterator(
                    String.valueOf(entry.getValue())));
          }
        }

        return Status.OK;
      }

    } catch (Exception e) {
      return Status.ERROR;
    }
  }

  @Override
  public Status scan(
      String table,
      String startkey,
      int recordcount,
      Set<String> fields,
      Vector<HashMap<String, ByteIterator>> result) {

    try {
      String credentials = username + ":" + password;

      String encodedCredentials = Base64.getEncoder().encodeToString(
          credentials.getBytes(StandardCharsets.UTF_8));

      String encodedStartKey = URLEncoder.encode(
          "\"" + startkey + "\"",
          "UTF-8");

      String url = couchDbUrl
          + "/" + database
          + "/_all_docs"
          + "?include_docs=true"
          + "&startkey=" + encodedStartKey
          + "&limit=" + recordcount;

      HttpGet request = new HttpGet(url);

      request.setHeader(
          "Authorization",
          "Basic " + encodedCredentials);

      try (CloseableHttpResponse response = httpClient.execute(request)) {

        int statusCode = response.getStatusLine().getStatusCode();

        if (statusCode != 200) {
          EntityUtils.consume(response.getEntity());
          return Status.ERROR;
        }

        String json = EntityUtils.toString(response.getEntity());

        Map<String, Object> responseBody = objectMapper.readValue(json, Map.class);

        Object rowsObject = responseBody.get("rows");

        if (!(rowsObject instanceof java.util.List)) {
          return Status.ERROR;
        }

        java.util.List<Map<String, Object>> rows = (java.util.List<Map<String, Object>>) rowsObject;

        for (Map<String, Object> row : rows) {

          Object documentObject = row.get("doc");

          if (!(documentObject instanceof Map)) {
            continue;
          }

          Map<String, Object> document = (Map<String, Object>) documentObject;

          HashMap<String, ByteIterator> record = new HashMap<>();

          for (Map.Entry<String, Object> entry : document.entrySet()) {

            String field = entry.getKey();

            if (field.equals("_id") || field.equals("_rev")) {
              continue;
            }

            if (fields == null || fields.contains(field)) {
              record.put(
                  field,
                  new site.ycsb.StringByteIterator(
                      String.valueOf(entry.getValue())));
            }
          }

          result.add(record);
        }

        return Status.OK;
      }

    } catch (Exception e) {
      e.printStackTrace();
      return Status.ERROR;
    }
  }

  @Override
  public Status update(
      String table,
      String key,
      Map<String, ByteIterator> values) {

    try {
      String url = couchDbUrl + "/" + database + "/" + key;

      // First, retrieve the current document.
      HttpGet getRequest = new HttpGet(url);

      String credentials = username + ":" + password;

      String encodedCredentials = Base64.getEncoder().encodeToString(
          credentials.getBytes(StandardCharsets.UTF_8));

      getRequest.setHeader(
          "Authorization",
          "Basic " + encodedCredentials);

      try (CloseableHttpResponse getResponse = httpClient.execute(getRequest)) {

        int statusCode = getResponse.getStatusLine().getStatusCode();

        if (statusCode == 404) {
          EntityUtils.consume(getResponse.getEntity());
          return Status.NOT_FOUND;
        }

        if (statusCode != 200) {
          EntityUtils.consume(getResponse.getEntity());
          return Status.ERROR;
        }

        String json = EntityUtils.toString(getResponse.getEntity());

        Map<String, Object> document = objectMapper.readValue(json, Map.class);

        Object revision = document.get("_rev");

        if (revision == null) {
          return Status.ERROR;
        }

        // Update the fields requested by YCSB.
        for (Map.Entry<String, ByteIterator> entry : values.entrySet()) {
          document.put(entry.getKey(), entry.getValue().toString());
        }

        String updatedJson = objectMapper.writeValueAsString(document);

        // Send the updated document back to CouchDB.
        HttpPut putRequest = new HttpPut(url);

        putRequest.setHeader(
            "Authorization",
            "Basic " + encodedCredentials);

        putRequest.setEntity(new StringEntity(
            updatedJson,
            ContentType.APPLICATION_JSON));

        try (CloseableHttpResponse putResponse = httpClient.execute(putRequest)) {

          int putStatusCode = putResponse.getStatusLine().getStatusCode();

          EntityUtils.consume(putResponse.getEntity());

          if (putStatusCode == 201 || putStatusCode == 202) {
            return Status.OK;
          }

          if (putStatusCode == 409) {
            return Status.ERROR;
          }

          return Status.ERROR;
        }
      }

    } catch (Exception e) {
      e.printStackTrace();
      return Status.ERROR;
    }
  }

  @Override
  public Status insert(
      String table,
      String key,
      Map<String, ByteIterator> values) {

    try {
      Map<String, String> document = new HashMap<>();

      document.put("_id", key);

      for (Map.Entry<String, ByteIterator> entry : values.entrySet()) {
        document.put(entry.getKey(), entry.getValue().toString());
      }

      String json = objectMapper.writeValueAsString(document);

      String url = couchDbUrl + "/" + database + "/" + key;

      HttpPut request = new HttpPut(url);

      String credentials = username + ":" + password;

      String encodedCredentials = Base64.getEncoder().encodeToString(
          credentials.getBytes(StandardCharsets.UTF_8));

      request.setHeader(
          "Authorization",
          "Basic " + encodedCredentials);

      request.setEntity(new StringEntity(
          json,
          ContentType.APPLICATION_JSON));

      try (CloseableHttpResponse response = httpClient.execute(request)) {

        int statusCode = response.getStatusLine().getStatusCode();

        String responseBody = EntityUtils.toString(response.getEntity());

        System.out.println(
            "CouchDB INSERT HTTP status: " + statusCode);

        System.out.println(
            "CouchDB INSERT response: " + responseBody);

        if (statusCode == 201 || statusCode == 202) {
          return Status.OK;
        }

        if (statusCode == 409) {
          return Status.ERROR;
        }

        return Status.ERROR;
      }

    } catch (Exception e) {
      e.printStackTrace();
      return Status.ERROR;
    }
  }

  @Override
  public Status delete(
      String table,
      String key) {

    try {
      String url = couchDbUrl + "/" + database + "/" + key;

      String credentials = username + ":" + password;

      String encodedCredentials = Base64.getEncoder().encodeToString(
          credentials.getBytes(StandardCharsets.UTF_8));

      // First, retrieve the current document to get its revision.
      HttpGet getRequest = new HttpGet(url);

      getRequest.setHeader(
          "Authorization",
          "Basic " + encodedCredentials);

      try (CloseableHttpResponse getResponse = httpClient.execute(getRequest)) {

        int statusCode = getResponse.getStatusLine().getStatusCode();

        if (statusCode == 404) {
          EntityUtils.consume(getResponse.getEntity());
          return Status.NOT_FOUND;
        }

        if (statusCode != 200) {
          EntityUtils.consume(getResponse.getEntity());
          return Status.ERROR;
        }

        String json = EntityUtils.toString(getResponse.getEntity());

        Map<String, Object> document = objectMapper.readValue(json, Map.class);

        Object revision = document.get("_rev");

        if (revision == null) {
          return Status.ERROR;
        }

        // Delete the document using its current revision.
        String deleteUrl = url + "?rev=" + revision;

        org.apache.http.client.methods.HttpDelete deleteRequest = new org.apache.http.client.methods.HttpDelete(
            deleteUrl);

        deleteRequest.setHeader(
            "Authorization",
            "Basic " + encodedCredentials);

        try (CloseableHttpResponse deleteResponse = httpClient.execute(deleteRequest)) {

          int deleteStatusCode = deleteResponse.getStatusLine().getStatusCode();

          EntityUtils.consume(deleteResponse.getEntity());

          if (deleteStatusCode == 200) {
            return Status.OK;
          }

          if (deleteStatusCode == 404) {
            return Status.NOT_FOUND;
          }

          if (deleteStatusCode == 409) {
            return Status.ERROR;
          }

          return Status.ERROR;
        }
      }

    } catch (Exception e) {
      e.printStackTrace();
      return Status.ERROR;
    }
  }
}
