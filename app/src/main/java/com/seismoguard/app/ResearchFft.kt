package com.seismoguard.app
import kotlin.math.*
object ResearchFft {
    fun transform(re:DoubleArray,im:DoubleArray,inverse:Boolean=false){
        val n=re.size
        require(n in 2..262144 && (n and (n-1))==0 && im.size==n && re!==im)
        require(re.all{it.isFinite()} && im.all{it.isFinite()})
        var j=0
        for(i in 1 until n){
            var bit=n shr 1
            while((j and bit)!=0){j=j xor bit;bit=bit shr 1}
            j=j xor bit
            if(i<j){val a=re[i];re[i]=re[j];re[j]=a;val b=im[i];im[i]=im[j];im[j]=b}
        }
        var len=2
        while(len<=n){
            val angle=(if(inverse)2 else -2)*PI/len
            for(base in 0 until n step len)for(k in 0 until len/2){
                val u=base+k;val v=u+len/2
                val c=cos(angle*k);val s=sin(angle*k)
                val x=re[v]*c-im[v]*s;val y=re[v]*s+im[v]*c
                re[v]=re[u]-x;im[v]=im[u]-y;re[u]+=x;im[u]+=y
            }
            len*=2
        }
        if(inverse)for(i in 0 until n){re[i]/=n.toDouble();im[i]/=n.toDouble()}
        require(re.all{it.isFinite()} && im.all{it.isFinite()})
    }
}
