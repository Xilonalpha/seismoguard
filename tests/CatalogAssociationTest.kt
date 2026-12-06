import com.seismoguard.app.*
fun main(){
val a=CatalogEvent("USGS","a",100000,"test",null,0.0,0.0,10.0)
val b=a.copy(source="EMSC",id="b",utcMillis=110000)
check(CatalogAssociation.groups(listOf(a,b)).size==1)
check(CatalogAssociation.groups(listOf(a,b.copy(latitude=2.0))).size==2)
check(CatalogAssociation.groups(listOf(a,b.copy(utcMillis=130000))).size==2)
check(CatalogAssociation.groups(listOf(a,b.copy(source="USGS"))).size==2)
check(CatalogAssociation.groups(listOf(a,b.copy(latitude=null))).size==2)
check(CatalogAssociation.groups(listOf(a,a)).size==1)
check(CatalogAssociation.groups(listOf(a,b.copy(depthKm=100.0))).size==2)
println("7/7 PASS")
}
