package site.ycsb.db;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.Vector;

import org.bson.Document;

import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.result.DeleteResult;
import com.mongodb.client.result.UpdateResult;

import site.ycsb.ByteIterator;
import site.ycsb.DB;
import site.ycsb.DBException;
import site.ycsb.Status;

import static com.mongodb.client.model.Filters.eq;
import static com.mongodb.client.model.Filters.gte;

/**
 * YCSB client for MongoDB.
 */
public class MongoDbClient extends DB {

  private MongoClient mongoClient;

  private MongoDatabase database;

  @Override
  public void init() throws DBException {

    Properties properties = getProperties();

    String url = properties.getProperty(
        "mongodb.url",
        "mongodb://admin:admin@localhost:27017/ycsb?authSource=admin");

    String databaseName = properties.getProperty(
        "mongodb.database",
        "ycsb");

    mongoClient = MongoClients.create(url);

    database = mongoClient.getDatabase(databaseName);

    System.out.println("MongoDB connection initialized");
  }

  @Override
  public void cleanup() throws DBException {

    if (mongoClient != null) {

      mongoClient.close();

      System.out.println("MongoDB connection closed");
    }
  }

  @Override
  public Status read(
      String table,
      String key,
      Set<String> fields,
      Map<String, ByteIterator> result) {

    try {

      MongoCollection<Document> collection = database.getCollection(table);

      Document document = collection
          .find(eq("_id", key))
          .first();

      if (document == null) {
        return Status.NOT_FOUND;
      }

      for (Map.Entry<String, Object> entry : document.entrySet()) {

        String field = entry.getKey();

        if (field.equals("_id")) {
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

    } catch (Exception e) {

      e.printStackTrace();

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

      MongoCollection<Document> collection = database.getCollection(table);

      FindIterable<Document> documents = collection
          .find(gte("_id", startkey))
          .limit(recordcount);

      for (Document document : documents) {

        HashMap<String, ByteIterator> record = new HashMap<>();

        for (Map.Entry<String, Object> entry : document.entrySet()) {

          String field = entry.getKey();

          if (field.equals("_id")) {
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

      MongoCollection<Document> collection = database.getCollection(table);

      Document updateDocument = new Document();

      for (Map.Entry<String, ByteIterator> entry : values.entrySet()) {

        updateDocument.put(
            entry.getKey(),
            entry.getValue().toString());
      }

      UpdateResult result = collection.updateOne(
          eq("_id", key),
          new Document("$set", updateDocument));

      if (result.getMatchedCount() == 0) {
        return Status.NOT_FOUND;
      }

      return Status.OK;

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

      MongoCollection<Document> collection = database.getCollection(table);

      Document document = new Document("_id", key);

      for (Map.Entry<String, ByteIterator> entry : values.entrySet()) {

        document.put(
            entry.getKey(),
            entry.getValue().toString());
      }

      collection.insertOne(document);

      return Status.OK;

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

      MongoCollection<Document> collection = database.getCollection(table);

      DeleteResult result = collection.deleteOne(
          eq("_id", key));

      if (result.getDeletedCount() == 0) {
        return Status.NOT_FOUND;
      }

      return Status.OK;

    } catch (Exception e) {

      e.printStackTrace();

      return Status.ERROR;
    }
  }

}