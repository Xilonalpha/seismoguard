package com.seismoguard.app

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo

/** Discovery is only a hint: the existing encrypted transport and station trust remain mandatory. */
class LanDiscovery(context: Context, private val found: (String,String?)->Unit = {_,_->}, private val report: (String)->Unit) {
 private val strings=context
 private val manager=context.getSystemService(Context.NSD_SERVICE) as NsdManager
 private val type="_seismoguard._tcp."
 private var registration:NsdManager.RegistrationListener?=null
 private var discovery:NsdManager.DiscoveryListener?=null
 private var generation=0L
 private val identities=mutableMapOf<String,String>()
 @Synchronized fun target(name:String):String?=identities[name]
 private var resolving=false
 private val pending=java.util.ArrayDeque<NsdServiceInfo>()
 private val seen=mutableSetOf<String>()
 @Synchronized fun advertise(){
  check(registration==null)
  val listener=object:NsdManager.RegistrationListener{
   override fun onServiceRegistered(info:NsdServiceInfo){report(strings.getString(R.string.sg_engine_3, info.serviceName))}
   override fun onRegistrationFailed(info:NsdServiceInfo,code:Int){report(strings.getString(R.string.sg_engine_4, code))}
   override fun onServiceUnregistered(info:NsdServiceInfo){}
   override fun onUnregistrationFailed(info:NsdServiceInfo,code:Int){report(strings.getString(R.string.sg_engine_5, code))}
  }
  registration=listener
  try{manager.registerService(NsdServiceInfo().apply{serviceName="SeismoGuard";serviceType=type;port=LanTransport.PORT;setAttribute("station",StationIdentity.id())},NsdManager.PROTOCOL_DNS_SD,listener)}catch(e:Exception){registration=null;throw e}
 }
 @Synchronized fun scan(){
  check(discovery==null);val token=++generation
  val listener=object:NsdManager.DiscoveryListener{
   override fun onDiscoveryStarted(t:String){report(strings.getString(R.string.sg_engine_6))}
   override fun onDiscoveryStopped(t:String){}
   override fun onStartDiscoveryFailed(t:String,code:Int){synchronized(this@LanDiscovery){if(token==generation){discovery=null;generation++;pending.clear();seen.clear();identities.clear()}};report(strings.getString(R.string.sg_engine_7, code))}
   override fun onStopDiscoveryFailed(t:String,code:Int){report(strings.getString(R.string.sg_engine_8, code))}
   override fun onServiceLost(info:NsdServiceInfo){synchronized(this@LanDiscovery){if(token!=generation)return;seen.remove(info.serviceName);identities.remove(info.serviceName);found(info.serviceName,null);pending.removeAll{it.serviceName==info.serviceName}}}
   override fun onServiceFound(info:NsdServiceInfo){synchronized(this@LanDiscovery){if(token==generation && info.serviceType.trimEnd('.')==type.trimEnd('.') && seen.size<64 && seen.add(info.serviceName)){pending.add(info);next(token)}}}
  }
  discovery=listener
  try{manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,listener)}catch(e:Exception){discovery=null;throw e}
 }
 @Synchronized private fun next(token:Long){
  if(token!=generation || resolving || pending.isEmpty())return
  resolving=true;val info=pending.removeFirst()
  fun done(){synchronized(this){resolving=false;next(generation)}}
  try{manager.resolveService(info,object:NsdManager.ResolveListener{
   override fun onResolveFailed(info:NsdServiceInfo,code:Int){synchronized(this@LanDiscovery){if(token==generation){seen.remove(info.serviceName);identities.remove(info.serviceName)}};done()}
   override fun onServiceResolved(info:NsdServiceInfo){try{synchronized(this@LanDiscovery){if(token==generation && info.serviceName in seen && info.port==LanTransport.PORT){val ip=info.host?.hostAddress;if(ip!=null && runCatching{LanTransport.localAddress(ip)}.isSuccess){report(strings.getString(R.string.sg_engine_9, info.serviceName, ip));info.attributes["station"]?.toString(Charsets.US_ASCII)?.takeIf{DynamicDestination.validId(it)}?.let{identities[info.serviceName]=it};found(info.serviceName,ip)}}}}finally{done()}}
  })}catch(e:Exception){done()}
 }
 @Synchronized fun stop(){generation++;pending.clear();seen.clear();identities.clear();discovery?.let{runCatching{manager.stopServiceDiscovery(it)}};discovery=null;registration?.let{runCatching{manager.unregisterService(it)}};registration=null}
}
