package com.pcgame.launcher

import android.content.Context
import org.json.JSONObject
import java.io.File

data class GameProfile(val width: Int = 1280, val height: Int = 720, val graphics: String = "auto", val controls: String = "touch-default")

class GameProfiles(context: Context) {
 private val root = File(context.filesDir, "pcgame/profiles")
 fun load(id: String): GameProfile {
  val f = profileFile(id)
  if (!f.isFile) return GameProfile()
  return try { val j=JSONObject(f.readText()); GameProfile(j.optInt("width",1280).coerceIn(640,3840),j.optInt("height",720).coerceIn(480,2160),j.optString("graphics","auto").takeIf { it in setOf("auto","dxvk","vkd3d","dxvk-vkd3d","wined3d") } ?: "auto",j.optString("controls","touch-default").takeIf { it in setOf("touch-default","keyboard-mouse","gamepad") } ?: "touch-default") } catch (_:Exception) { GameProfile() }
 }
 fun save(id: String,p: GameProfile) {
  val f=profileFile(id); check(f.parentFile?.exists()==true || f.parentFile?.mkdirs()==true)
  val j=JSONObject().put("width",p.width.coerceIn(640,3840)).put("height",p.height.coerceIn(480,2160)).put("graphics",p.graphics).put("controls",p.controls)
  val tmp=File(f.parentFile,f.name+".tmp"); tmp.writeText(j.toString(2)); check(tmp.renameTo(f)) { "Gagal menyimpan profil." }
 }
 private fun profileFile(id:String):File { require(id.matches(Regex("[A-Za-z0-9-]{1,64}"))); return File(root,"$id.json") }
}
