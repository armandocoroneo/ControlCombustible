package com.armando.controlcombustible
import android.content.*
class BootReceiver: BroadcastReceiver(){
 override fun onReceive(c:Context,i:Intent){
  val a=Intent(c,MainActivity::class.java); a.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); c.startActivity(a)
 }
}
