package com.seismoguard.app

import android.content.Context
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Resolve again for every delivery attempt. Discovery is not authentication. */
object DynamicResolver {
    fun resolve(context:Context,target:String,stopped:()->Boolean):String {
        val id=DynamicDestination.id(target)?:return target
        val result=AtomicReference<String?>();val ready=CountDownLatch(1)
        lateinit var discovery:LanDiscovery
        discovery=LanDiscovery(context,found={name,ip->
            if(ip!=null && discovery.target(name)==id){result.compareAndSet(null,ip);ready.countDown()}
        }){}
        try {
            discovery.scan()
            val deadline=android.os.SystemClock.elapsedRealtime()+15000
            while(!stopped() && android.os.SystemClock.elapsedRealtime()<deadline){
                if(ready.await(250,TimeUnit.MILLISECONDS))return result.get()?:throw IOException("Stație indisponibilă")
            }
            throw IOException("Stație indisponibilă")
        } catch(e:InterruptedException){Thread.currentThread().interrupt();throw IOException(e)}
          catch(e:RuntimeException){throw IOException(e)}
        finally {discovery.stop()}
    }
}
