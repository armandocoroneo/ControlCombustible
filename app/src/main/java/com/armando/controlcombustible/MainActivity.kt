package com.armando.controlcombustible
import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.database.sqlite.*
import android.graphics.Color
import android.location.*
import android.os.Bundle
import android.text.*
import android.view.Gravity
import android.widget.*
import java.text.SimpleDateFormat
import java.util.*

class Db(c:Context):SQLiteOpenHelper(c,"control.db",null,1){
 override fun onCreate(d:SQLiteDatabase){
  d.execSQL("CREATE TABLE cargas(id INTEGER PRIMARY KEY,fecha TEXT,precio REAL,total REAL,litros REAL,km REAL)")
  d.execSQL("CREATE TABLE mant(id INTEGER PRIMARY KEY,fecha TEXT,tipo TEXT,km REAL,intervalo REAL,proximo REAL)")
  d.execSQL("CREATE TABLE comentarios(id INTEGER PRIMARY KEY,fecha TEXT,texto TEXT)")
  d.execSQL("CREATE TABLE mediciones(id INTEGER PRIMARY KEY,fecha TEXT,nombre TEXT,km REAL)")
 }
 override fun onUpgrade(d:SQLiteDatabase,o:Int,n:Int){}
}

class MainActivity:Activity(),LocationListener{
 lateinit var db:Db; lateinit var prefs:SharedPreferences
 lateinit var txtVel:TextView; lateinit var txtKm:TextView; lateinit var txtAvisos:TextView; lateinit var txtUltima:TextView
 var lastLoc:Location?=null; var medirTxt:TextView?=null
 fun totalKm()=prefs.getFloat("total",0f).toDouble()
 fun fecha()=SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US).format(Date())
 fun f(v:Double)=String.format(Locale.US,"%.2f",v)
 override fun onCreate(b:Bundle?){
  super.onCreate(b); db=Db(this); prefs=getSharedPreferences("cfg",MODE_PRIVATE)
  val root=LinearLayout(this); root.orientation=LinearLayout.VERTICAL; root.setPadding(24,16,24,16); root.setBackgroundColor(Color.rgb(18,18,18))
  fun tv(s:String,size:Float,color:Int=Color.WHITE):TextView{val t=TextView(this);t.text=s;t.textSize=size;t.setTextColor(color);t.gravity=Gravity.CENTER;root.addView(t);return t}
  txtVel=tv("0 km/h",54f,Color.CYAN)
  txtKm=tv("",24f)
  txtUltima=tv("",18f,Color.LTGRAY)
  txtAvisos=tv("",20f,Color.YELLOW)
  val fila=LinearLayout(this); fila.orientation=LinearLayout.HORIZONTAL; root.addView(fila)
  fun btn(s:String,accion:()->Unit){val bt=Button(this);bt.text=s;bt.textSize=18f;bt.layoutParams=LinearLayout.LayoutParams(0,120,1f);bt.setOnClickListener{accion()};fila.addView(bt)}
  btn("+ Carga"){carga()}; btn("+ Mantenimiento"){mantenimiento()}; btn("Comentario"){comentario()}
  val fila2=LinearLayout(this); fila2.orientation=LinearLayout.HORIZONTAL; root.addView(fila2)
  fun btn2(s:String,accion:()->Unit){val bt=Button(this);bt.text=s;bt.textSize=18f;bt.layoutParams=LinearLayout.LayoutParams(0,120,1f);bt.setOnClickListener{accion()};fila2.addView(bt)}
  btn2("Medir distancia"){medir()}; btn2("Historial"){historial()}; btn2("Reset"){reset()}
  val scroll=ScrollView(this); scroll.addView(root); setContentView(scroll)
  if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED)
   requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),1) else iniciarGps()
  refrescar()
 }
 fun iniciarGps(){try{val lm=getSystemService(LOCATION_SERVICE) as LocationManager;lm.requestLocationUpdates(LocationManager.GPS_PROVIDER,1000L,1f,this)}catch(e:Exception){}}
 override fun onRequestPermissionsResult(r:Int,p:Array<out String>,g:IntArray){if(g.isNotEmpty()&&g[0]==PackageManager.PERMISSION_GRANTED)iniciarGps()}
 override fun onLocationChanged(loc:Location){
  val vel=if(loc.hasSpeed())loc.speed*3.6 else 0.0
  txtVel.text="${vel.toInt()} km/h"
  val ant=lastLoc
  if(ant!=null && loc.accuracy<40f){
   val d=ant.distanceTo(loc).toDouble()
   if(d in 3.0..500.0){
    val km=d/1000.0
    prefs.edit().putFloat("total",(totalKm()+km).toFloat())
     .putFloat("recorrido",prefs.getFloat("recorrido",0f)+km.toFloat()).apply()
    if(prefs.getBoolean("midiendo",false)&&!prefs.getBoolean("pausado",false))
     prefs.edit().putFloat("medicion",prefs.getFloat("medicion",0f)+km.toFloat()).apply()
   }
  }
  lastLoc=loc; refrescar()
 }
 fun refrescar(){
  txtKm.text="Recorrido: ${f(prefs.getFloat("recorrido",0f).toDouble())} km    Total: ${f(totalKm())} km"
  medirTxt?.text="${f(prefs.getFloat("medicion",0f).toDouble())} km"
  val c=db.readableDatabase.rawQuery("SELECT total,litros FROM cargas ORDER BY id DESC LIMIT 1",null)
  txtUltima.text=if(c.moveToFirst())"Última carga: ${f(c.getDouble(1))} L  |  Bs ${f(c.getDouble(0))}" else "Sin cargas todavía"; c.close()
  val m=db.readableDatabase.rawQuery("SELECT tipo,proximo FROM mant WHERE id IN (SELECT MAX(id) FROM mant GROUP BY tipo) ORDER BY proximo",null)
  val sb=StringBuilder()
  while(m.moveToNext()){val faltan=m.getDouble(1)-totalKm();sb.append("${m.getString(0)}: ${if(faltan>=0)"faltan ${f(faltan)} km" else "PASADO por ${f(-faltan)} km"}\n")}
  m.close(); txtAvisos.text=if(sb.isEmpty())"Sin mantenimientos" else sb.toString().trim()
 }
 fun campo(hint:String,valor:String="",decimal:Boolean=true):EditText{
  val e=EditText(this);e.hint=hint;e.setText(valor);e.textSize=24f
  e.inputType=if(decimal)InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL else InputType.TYPE_CLASS_TEXT
  return e
 }
 fun caja(vararg vistas:android.view.View):LinearLayout{val l=LinearLayout(this);l.orientation=LinearLayout.VERTICAL;l.setPadding(30,10,30,10);vistas.forEach{l.addView(it)};return l}
 fun carga(){
  val precio=campo("Precio Bs/L",prefs.getString("precio","3.74") ?: "3.74")
  val total=campo("Total pagado Bs")
  val litros=TextView(this);litros.textSize=34f;litros.gravity=Gravity.CENTER;litros.text="= 0.00 L"
  fun calc(){val p=precio.text.toString().toDoubleOrNull()?:0.0;val t=total.text.toString().toDoubleOrNull()?:0.0
   litros.text="= ${if(p>0)f(t/p) else "0.00"} L"}
  val w=object:TextWatcher{override fun afterTextChanged(s:Editable?){calc()};override fun beforeTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){};override fun onTextChanged(s:CharSequence?,a:Int,b:Int,c:Int){}}
  precio.addTextChangedListener(w);total.addTextChangedListener(w);calc()
  AlertDialog.Builder(this).setTitle("Carga de combustible").setView(caja(precio,total,litros))
   .setPositiveButton("Guardar"){_,_ ->
    val p=precio.text.toString().toDoubleOrNull()?:0.0;val t=total.text.toString().toDoubleOrNull()?:0.0
    if(p<=0||t<=0){Toast.makeText(this,"Precio y total deben ser mayores que 0",Toast.LENGTH_LONG).show();return@setPositiveButton}
    prefs.edit().putString("precio",precio.text.toString()).apply()
    val v=ContentValues();v.put("fecha",fecha());v.put("precio",p);v.put("total",t);v.put("litros",t/p);v.put("km",totalKm())
    db.writableDatabase.insert("cargas",null,v);refrescar()
   }.setNegativeButton("Cancelar",null).show()
 }
 fun mantenimiento(){
  val tipo=campo("Tipo: Aceite motor, Aceite caja, Lavado...", "", false)
  val cada=campo("Cada cuántos km")
  AlertDialog.Builder(this).setTitle("Mantenimiento").setView(caja(tipo,cada))
   .setPositiveButton("Guardar"){_,_ ->
    val inter=cada.text.toString().toDoubleOrNull()?:0.0
    if(tipo.text.isBlank()||inter<=0){Toast.makeText(this,"Falta tipo o intervalo",Toast.LENGTH_LONG).show();return@setPositiveButton}
    val v=ContentValues();v.put("fecha",fecha());v.put("tipo",tipo.text.toString().trim());v.put("km",totalKm());v.put("intervalo",inter);v.put("proximo",totalKm()+inter)
    db.writableDatabase.insert("mant",null,v);refrescar()
   }.setNegativeButton("Cancelar",null).show()
 }
 fun comentario(){
  val texto=campo("Comentario","",false)
  AlertDialog.Builder(this).setTitle("Comentario").setView(caja(texto))
   .setPositiveButton("Guardar"){_,_ ->val v=ContentValues();v.put("fecha",fecha());v.put("texto",texto.text.toString());db.writableDatabase.insert("comentarios",null,v)}
   .setNegativeButton("Cancelar",null).show()
 }
 fun medir(){
  val dist=TextView(this);dist.textSize=44f;dist.gravity=Gravity.CENTER;medirTxt=dist
  dist.text="${f(prefs.getFloat("medicion",0f).toDouble())} km"
  val bIni=Button(this);bIni.text="Iniciar en 0"
  val bPau=Button(this);bPau.text="Pausar / Seguir"
  val bFin=Button(this);bFin.text="Terminar"
  val dlg=AlertDialog.Builder(this).setTitle("Medir distancia").setView(caja(dist,bIni,bPau,bFin)).setNegativeButton("Cerrar",null).create()
  bIni.setOnClickListener{prefs.edit().putFloat("medicion",0f).putBoolean("midiendo",true).putBoolean("pausado",false).apply();refrescar()}
  bPau.setOnClickListener{val p=!prefs.getBoolean("pausado",false);prefs.edit().putBoolean("pausado",p).apply();Toast.makeText(this,if(p)"Pausado" else "Midiendo",Toast.LENGTH_SHORT).show()}
  bFin.setOnClickListener{
   prefs.edit().putBoolean("midiendo",false).apply();dlg.dismiss()
   val km=prefs.getFloat("medicion",0f).toDouble()
   val nombre=campo("Nombre (opcional)","",false)
   AlertDialog.Builder(this).setTitle("Distancia: ${f(km)} km").setView(caja(nombre))
    .setPositiveButton("Guardar"){_,_ ->val v=ContentValues();v.put("fecha",fecha());v.put("nombre",nombre.text.toString());v.put("km",km);db.writableDatabase.insert("mediciones",null,v)}
    .setNegativeButton("No guardar",null).show()
  }
  dlg.show()
 }
 fun historial(){
  val sb=StringBuilder()
  fun seccion(titulo:String,sql:String){sb.append("\n$titulo\n");val c=db.readableDatabase.rawQuery(sql,null)
   while(c.moveToNext()){for(i in 0 until c.columnCount)sb.append(c.getString(i)).append("  ");sb.append("\n")};c.close()}
  seccion("CARGAS","SELECT fecha,total,litros,km FROM cargas ORDER BY id DESC LIMIT 20")
  seccion("MANTENIMIENTO","SELECT fecha,tipo,intervalo,proximo FROM mant ORDER BY id DESC LIMIT 20")
  seccion("MEDICIONES","SELECT fecha,nombre,km FROM mediciones ORDER BY id DESC LIMIT 20")
  seccion("COMENTARIOS","SELECT fecha,texto FROM comentarios ORDER BY id DESC LIMIT 20")
  val t=TextView(this);t.text=sb.toString();t.textSize=16f
  val s=ScrollView(this);s.addView(t)
  AlertDialog.Builder(this).setTitle("Historial").setView(s).setPositiveButton("Cerrar",null).show()
 }
 fun reset(){
  val pin=campo("Clave de 3 dígitos");pin.inputType=InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
  val guardada=prefs.getString("pin",null)
  AlertDialog.Builder(this).setTitle(if(guardada==null)"Crear clave de 3 dígitos" else "Clave para reset")
   .setView(caja(pin)).setPositiveButton("Aceptar"){_,_ ->
    val p=pin.text.toString()
    if(guardada==null){if(p.length==3){prefs.edit().putString("pin",p).putFloat("recorrido",0f).apply();refrescar()}else Toast.makeText(this,"Deben ser 3 dígitos",Toast.LENGTH_LONG).show()}
    else if(p==guardada){prefs.edit().putFloat("recorrido",0f).apply();refrescar()}
    else Toast.makeText(this,"Clave incorrecta",Toast.LENGTH_LONG).show()
   }.setNegativeButton("Cancelar",null).show()
 }
}
