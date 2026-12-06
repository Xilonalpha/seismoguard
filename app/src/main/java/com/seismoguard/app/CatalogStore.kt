package com.seismoguard.app
import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
class CatalogStore(private val context: Context): SQLiteOpenHelper(context.applicationContext,"catalog.db",null,2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE events(source TEXT NOT NULL,id TEXT NOT NULL,utc INTEGER NOT NULL,place TEXT NOT NULL,mag REAL,lat REAL,lon REAL,depth REAL,magtype TEXT,author TEXT,eventtype TEXT,received INTEGER NOT NULL,PRIMARY KEY(source,id))")
        db.execSQL("CREATE INDEX event_time ON events(utc)")
        createStatus(db)
    }
    private fun createStatus(db: SQLiteDatabase) { db.execSQL("CREATE TABLE IF NOT EXISTS sync_status(source TEXT PRIMARY KEY, attempted INTEGER NOT NULL, successful INTEGER, count INTEGER, error TEXT)") }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion:Int,newVersion:Int) { if(oldVersion<2) createStatus(db) }
    @Synchronized fun status(source:String, count:Int?, error:String?) {
        val db=writableDatabase; val now=System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.execSQL("INSERT OR IGNORE INTO sync_status(source,attempted) VALUES(?,?)",arrayOf(source,now))
            val v=ContentValues().apply { put("attempted",now); put("error",error); if(count!=null){put("successful",now);put("count",count)} }
            db.update("sync_status",v,"source=?",arrayOf(source)); db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    @Synchronized fun statusReport():String = readableDatabase.rawQuery("SELECT source,attempted,successful,count,error FROM sync_status ORDER BY source",null).use { c ->
        buildList { while(c.moveToNext()) add(context.getString(R.string.sg_engine_10, c.getString(0), if(c.isNull(2)) context.getString(R.string.sg_engine_11) else java.time.Instant.ofEpochMilli(c.getLong(2)).toString(), if(c.isNull(4)) "OK" else c.getString(4))) }.joinToString("\n")
    }
    @Synchronized fun save(events:List<CatalogEvent>) {
        val db=writableDatabase; val now=System.currentTimeMillis()
        db.beginTransaction()
        try {
            for(e in events) {
                val v=ContentValues().apply { put("source",e.source);put("id",e.id);put("utc",e.utcMillis);put("place",e.place);put("mag",e.magnitude);put("lat",e.latitude);put("lon",e.longitude);put("depth",e.depthKm);put("magtype",e.magnitudeType);put("author",e.author);put("eventtype",e.eventType);put("received",now) }
                check(db.insertWithOnConflict("events",null,v,SQLiteDatabase.CONFLICT_REPLACE)!=-1L)
            }
            db.delete("events","utc < ?",arrayOf((now-7*86400000L).toString()))
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    @Synchronized fun around(utc:Long):List<CatalogEvent> = readableDatabase.rawQuery("SELECT source,id,utc,place,mag,lat,lon,depth,magtype,author,eventtype FROM events WHERE utc BETWEEN ? AND ? ORDER BY utc DESC",arrayOf((utc-300000L).toString(),(utc+10000L).toString())).use { c ->
        buildList { while(c.moveToNext()) { fun n(i:Int):Double? = if(c.isNull(i)) null else c.getDouble(i)
            add(CatalogEvent(c.getString(0),c.getString(1),c.getLong(2),c.getString(3),n(4),n(5),n(6),n(7),c.getString(8),c.getString(9),c.getString(10))) } }
    }
    @Synchronized fun recent():List<CatalogEvent> = readableDatabase.rawQuery("SELECT source,id,utc,place,mag,lat,lon,depth,magtype,author,eventtype FROM events WHERE utc >= ? ORDER BY utc DESC LIMIT 5000",arrayOf((System.currentTimeMillis()-86400000L).toString())).use { c ->
        buildList { while(c.moveToNext()) { fun n(i:Int):Double? = if(c.isNull(i)) null else c.getDouble(i)
            add(CatalogEvent(c.getString(0),c.getString(1),c.getLong(2),c.getString(3),n(4),n(5),n(6),n(7),c.getString(8),c.getString(9),c.getString(10))) } }
    }
}
