package com.seismoguard.app

import android.content.Context
import android.graphics.Path
import org.json.JSONArray
import org.json.JSONObject

/** Natural Earth generalized land polygons, longitude and negative latitude in degrees. */
object LandGeometry {
    fun load(context: Context): Path {
        val root=JSONObject(context.assets.open("ne_110m_land.geojson").bufferedReader().use { it.readText() })
        require(root.getString("type")=="FeatureCollection")
        val features=root.getJSONArray("features")
        val path=Path().apply { fillType=Path.FillType.EVEN_ODD }
        fun polygon(rings: JSONArray) {
            for(i in 0 until rings.length()) {
                val ring=rings.getJSONArray(i)
                require(ring.length()>=4)
                for(j in 0 until ring.length()) {
                    val point=ring.getJSONArray(j)
                    val lon=point.getDouble(0); val lat=point.getDouble(1)
                    require(lon in -180.0..180.0 && lat in -90.0..90.0)
                    if(j==0) path.moveTo(lon.toFloat(),-lat.toFloat()) else path.lineTo(lon.toFloat(),-lat.toFloat())
                }
                path.close()
            }
        }
        for(i in 0 until features.length()) {
            val geometry=features.getJSONObject(i).getJSONObject("geometry")
            val coordinates=geometry.getJSONArray("coordinates")
            when(geometry.getString("type")) {
                "Polygon" -> polygon(coordinates)
                "MultiPolygon" -> for(j in 0 until coordinates.length()) polygon(coordinates.getJSONArray(j))
                else -> error("Unsupported land geometry")
            }
        }
        require(!path.isEmpty)
        return path
    }
}
