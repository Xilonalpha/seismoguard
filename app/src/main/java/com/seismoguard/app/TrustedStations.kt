package com.seismoguard.app

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Base64

/** Explicit enrollment using independently checked fingerprint. Atomic replay protection. */
class TrustedStations(context:Context):SQLiteOpenHelper(context.applicationContext,"trusted_stations.db",null,4) {
 override fun onCreate(db:SQLiteDatabase){db.execSQL("CREATE TABLE peers(id TEXT PRIMARY KEY, public_key TEXT NOT NULL, last_seq INTEGER NOT NULL DEFAULT -1, active INTEGER NOT NULL DEFAULT 1, last_digest TEXT)");db.execSQL("CREATE TABLE picks(station TEXT PRIMARY KEY, csv TEXT NOT NULL, issued INTEGER NOT NULL, FOREIGN KEY(station) REFERENCES peers(id) ON DELETE CASCADE)");createHistory(db)}
 override fun onConfigure(db:SQLiteDatabase){db.setForeignKeyConstraintsEnabled(true)}
 override fun onUpgrade(db:SQLiteDatabase,oldVersion:Int,newVersion:Int){
  require(oldVersion in 1..3 && newVersion==4)
  if(oldVersion==1) db.execSQL("ALTER TABLE peers ADD COLUMN active INTEGER NOT NULL DEFAULT 1")
  if(oldVersion<3) db.execSQL("ALTER TABLE peers ADD COLUMN last_digest TEXT")
  createHistory(db)
  db.execSQL("INSERT INTO pick_history(station,seq,csv,issued,digest) SELECT p.station, s.last_seq,p.csv,p.issued,s.last_digest FROM picks p JOIN peers s ON p.station=s.id WHERE s.active=1")
 }
 private fun createHistory(db:SQLiteDatabase){
  db.execSQL("CREATE TABLE pick_history(station TEXT NOT NULL, seq INTEGER NOT NULL, csv TEXT NOT NULL, issued INTEGER NOT NULL, digest TEXT, PRIMARY KEY(station,seq), FOREIGN KEY(station) REFERENCES peers(id) ON DELETE CASCADE)")
  db.execSQL("CREATE INDEX pick_history_issued ON pick_history(issued)")
 }
 fun history(now:Long):List<StationExchange.Pick> = readableDatabase.query("pick_history",arrayOf("csv"),"issued BETWEEN ? AND ?",arrayOf((now-86400000L).toString(),now.toString()),null,null,"issued ASC, station ASC, seq ASC").use{c->buildList{while(c.moveToNext())add(StationExchange.parse(c.getString(0)).single())}}
 fun enroll(encoded:String,confirmedFingerprint:String):String {
  val id=SignedStationBatch.fingerprint(StationWire.publicKey(encoded));require(id==confirmedFingerprint)
  writableDatabase.insertWithOnConflict("peers",null,ContentValues().apply{put("id",id);put("public_key",encoded)},SQLiteDatabase.CONFLICT_IGNORE)
  writableDatabase.update("peers",ContentValues().apply{put("active",1)},"id=?",arrayOf(id))
  return id
 }
 fun revoke(id:String){val db=writableDatabase;db.beginTransaction();try{db.update("peers",ContentValues().apply{put("active",0);putNull("last_digest")},"id=?",arrayOf(id));db.delete("picks","station=?",arrayOf(id));db.delete("pick_history","station=?",arrayOf(id));db.setTransactionSuccessful()}finally{db.endTransaction()}}
 fun accept(bytes:ByteArray,now:Long, allowRetry:Boolean=false):StationExchange.Pick? {
  val e=runCatching{StationWire.decode(bytes)}.getOrNull()?:return null
  val db=writableDatabase;db.beginTransaction()
  try {
   val peer=db.query("peers",arrayOf("public_key","last_seq","last_digest"),"id=? AND active=1",arrayOf(e.station),null,null,null).use{if(it.moveToFirst()) Triple(it.getString(0),it.getLong(1),it.getString(2)) else null}?:return null
   val digest=DeliveryRetry.digest(bytes)
   if(allowRetry && DeliveryRetry.matches(e.sequence,peer.second,digest,peer.third)) {
    return SignedStationBatch.verify(e,StationWire.publicKey(peer.first),e.station,peer.second-1,now)
   }
   val pick=SignedStationBatch.verify(e,StationWire.publicKey(peer.first),e.station,peer.second,now)?:return null
   db.update("peers",ContentValues().apply{put("last_seq",e.sequence);put("last_digest",digest)},"id=?",arrayOf(e.station))
   db.insertWithOnConflict("picks",null,ContentValues().apply{put("station",e.station);put("csv",e.csv);put("issued",e.issuedMs)},SQLiteDatabase.CONFLICT_REPLACE).also{check(it!=-1L)}
   db.insertOrThrow("pick_history",null,ContentValues().apply{put("station",e.station);put("seq",e.sequence);put("csv",e.csv);put("issued",e.issuedMs);put("digest",digest)})
   db.setTransactionSuccessful();return pick
  } finally {db.endTransaction()}
 }
 fun researchKey(id:String):java.security.PublicKey? = readableDatabase.query("peers",arrayOf("public_key"),"id=? AND active=1",arrayOf(id),null,null,null).use { c ->
  if(c.moveToFirst()) runCatching { StationWire.publicKey(c.getString(0)) }.getOrNull() else null
 }
 fun recent(now:Long):List<StationExchange.Pick> = readableDatabase.query("picks",arrayOf("csv"),"issued BETWEEN ? AND ?",arrayOf((now-86400000L).toString(),now.toString()),null,null,"issued DESC","100").use{c->buildList{while(c.moveToNext())add(StationExchange.parse(c.getString(0)).single())}}
}
