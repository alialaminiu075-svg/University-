package com.alialamin.gpaplanner;
import android.app.*; import android.content.*; import android.database.Cursor; import android.net.Uri; import android.os.*;
import android.provider.CalendarContract; import android.provider.CalendarContract.*; import android.webkit.*;
import org.json.*; import java.io.*; import java.util.TimeZone;

public class Main extends Activity {
 static final long W=25*60000L, C=35*60000L;
 WebView web; String tag="",shared=""; ValueCallback<Uri[]> pick; String pending;

 @Override protected void onCreate(Bundle b){
  requestWindowFeature(1); super.onCreate(b);
  web=new WebView(this); setContentView(web);
  web.getSettings().setJavaScriptEnabled(true); web.getSettings().setSupportZoom(false); web.getSettings().setBuiltInZoomControls(false); web.setOverScrollMode(2); web.setVerticalScrollBarEnabled(false); web.getSettings().setDomStorageEnabled(true); web.getSettings().setDatabaseEnabled(true);
  web.addJavascriptInterface(new Bridge(),"Native"); web.addJavascriptInterface(new Theme(),"AndroidTheme");
  web.setWebViewClient(new WebViewClient(){
   @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){
    if(!"appassets.local".equals(r.getUrl().getHost()))return null;
    try{return new WebResourceResponse("text/html","utf-8",getAssets().open("index.html"));}catch(IOException e){return null;}}
   @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
    if("appassets.local".equals(r.getUrl().getHost()))return false;
    try{startActivity(new Intent(Intent.ACTION_VIEW,r.getUrl()));}catch(Exception e){} return true;}});
  web.setWebChromeClient(new WebChromeClient(){
   @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){
    if(pick!=null)pick.onReceiveValue(null); pick=cb;
    String[] a=p.getAcceptTypes(); Intent i=new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE);
    i.setType(a.length>0&&a[0].startsWith("image")?"image/*":"*/*");
    i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,p.getMode()==FileChooserParams.MODE_OPEN_MULTIPLE);
    startActivityForResult(i,1); return true;}});
  readTag(getIntent()); readText(getIntent()); web.loadUrl("https://appassets.local/index.html");
 }
 void readText(Intent i){CharSequence x=i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT); if(x==null)x=i.getCharSequenceExtra(Intent.EXTRA_TEXT); if(x!=null)shared=x.toString();}
 void readTag(Intent i){ android.nfc.Tag t=i.getParcelableExtra(android.nfc.NfcAdapter.EXTRA_TAG); if(t==null)return;
  StringBuilder s=new StringBuilder(); for(byte x:t.getId())s.append(String.format("%02X",x)); tag=s.toString(); }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i); readTag(i); readText(i); if(!shared.isEmpty())web.evaluateJavascript("window.onShared&&onShared()",null); if(!tag.isEmpty()){web.evaluateJavascript("window.onTag&&onTag('"+tag+"')",null); tag="";}}
 @Override protected void onPause(){super.onPause(); android.nfc.NfcAdapter n=android.nfc.NfcAdapter.getDefaultAdapter(this); if(n!=null)n.disableForegroundDispatch(this);}
 void gmail(String token,String err){web.evaluateJavascript("onGmail("+JSONObject.quote(token)+","+JSONObject.quote(err)+")",null);}
 @Override protected void onResume(){super.onResume(); android.nfc.NfcAdapter n=android.nfc.NfcAdapter.getDefaultAdapter(this);
  if(n!=null)n.enableForegroundDispatch(this,PendingIntent.getActivity(this,0,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0),null,null); web.evaluateJavascript("window.sysPull&&sysPull()",null);}
 @Override public void onBackPressed(){
  web.evaluateJavascript("(()=>{if(window.notesBack&&notesBack())return 1;const n=document.getElementById('nfc');if(n&&!n.hidden){n.hidden=true;return 1}const s=document.getElementById('stp');if(s&&!s.hidden){document.querySelector('#nav button').click();return 1}return 0})()",
   r->{ if("1".equals(r))return; if(web.canGoBack())web.goBack(); else finish(); });
 }
 @Override protected void onActivityResult(int q,int res,Intent d){
  if(q==4&&res==RESULT_OK&&d!=null){
   android.accounts.Account a=new android.accounts.Account(d.getStringExtra("authAccount"),"com.google");
   android.accounts.AccountManager.get(this).getAuthToken(a,"oauth2:https://www.googleapis.com/auth/gmail.readonly",null,this,f->{
    try{gmail(f.getResult().getString("authtoken"),"");}catch(Exception e){gmail("",""+e.getMessage());}},null);}
  if(q==1&&pick!=null){
   Uri[] u=null;
   if(res==RESULT_OK&&d!=null){ ClipData c=d.getClipData();
    if(c!=null){u=new Uri[c.getItemCount()];for(int i=0;i<u.length;i++)u[i]=c.getItemAt(i).getUri();}
    else if(d.getData()!=null)u=new Uri[]{d.getData()}; }
   pick.onReceiveValue(u); pick=null; }
  if(q==2&&res==RESULT_OK&&d!=null&&pending!=null){
   try(OutputStream o=getContentResolver().openOutputStream(d.getData())){o.write(pending.getBytes("UTF-8"));
    android.widget.Toast.makeText(this,"Backup saved",0).show();}
   catch(Exception e){android.widget.Toast.makeText(this,"Backup failed",1).show();} }
 }

 class Theme{ @JavascriptInterface public String getSeed(){
  return Build.VERSION.SDK_INT>=31?String.format("#%06x",0xFFFFFF&getColor(android.R.color.system_accent1_600)):"";}}

 class Bridge{
  @JavascriptInterface public void reminders(String json){prefs(Main.this,"remind").edit().putString("j",json).apply(); schedule(Main.this);}
  @JavascriptInterface public void widget(String json){prefs(Main.this,"widget").edit().putString("j",json).apply(); Widget.draw(Main.this);}
  @JavascriptInterface public void autoBackup(String text){try{
   SharedPreferences p=prefs(Main.this,"backup"); ContentResolver r=getContentResolver(); String u=p.getString("u",null);
   if(u!=null)try(OutputStream o=r.openOutputStream(Uri.parse(u),"wt")){o.write(text.getBytes("UTF-8"));return;}catch(Exception e){}
   ContentValues v=new ContentValues(); v.put("_display_name","gpa-auto-backup.json"); v.put("mime_type","application/json");
   Uri n=r.insert(android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
   try(OutputStream o=r.openOutputStream(n)){o.write(text.getBytes("UTF-8"));} p.edit().putString("u",n.toString()).apply();
  }catch(Exception e){}}
  @JavascriptInterface public void addEvent(String title,String ms){long s=Long.parseLong(ms);
   try{startActivity(new Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI).putExtra("title",title).putExtra("beginTime",s).putExtra("endTime",s+3600000L));}
   catch(Exception e){runOnUiThread(()->android.widget.Toast.makeText(Main.this,"No calendar app found",1).show());}}
  @JavascriptInterface public String takeText(){String t=shared; shared=""; return t;}
  @JavascriptInterface public String takeTag(){String t=tag; tag=""; return t;}
  @JavascriptInterface public void mail(){startActivityForResult(android.accounts.AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},null,null,null,null),4);}
  @JavascriptInterface public void forget(String t){android.accounts.AccountManager.get(Main.this).invalidateAuthToken("com.google",t);}
  @JavascriptInterface public void save(String name,String text){ pending=text;
   startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/json").putExtra(Intent.EXTRA_TITLE,name),2);}
  @JavascriptInterface public void ask(){
   java.util.List<String> l=new java.util.ArrayList<>();
   String[] all=Build.VERSION.SDK_INT>=33?new String[]{"android.permission.READ_CALENDAR","android.permission.WRITE_CALENDAR","android.permission.POST_NOTIFICATIONS"}:new String[]{"android.permission.READ_CALENDAR","android.permission.WRITE_CALENDAR"};
   for(String p:all)if(checkSelfPermission(p)!=0)l.add(p);
   if(!l.isEmpty())requestPermissions(l.toArray(new String[0]),3);}
  @JavascriptInterface public boolean cal(String json){
   if(checkSelfPermission("android.permission.WRITE_CALENDAR")!=0)return false;
   try{
    ContentResolver r=getContentResolver(); String n="GPA Planner", t=CalendarContract.ACCOUNT_TYPE_LOCAL;
    Uri cals=Calendars.CONTENT_URI.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true").appendQueryParameter("account_name",n).appendQueryParameter("account_type",t).build();
    long id=-1;
    try(Cursor c=r.query(Calendars.CONTENT_URI,new String[]{"_id"},"account_name=? AND account_type=?",new String[]{n,t},null)){if(c!=null&&c.moveToFirst())id=c.getLong(0);}
    if(id<0){ContentValues v=new ContentValues(); v.put("account_name",n); v.put("account_type",t); v.put("name",n); v.put("calendar_displayName",n);
     v.put("calendar_color",0xFF6750A4); v.put("calendar_access_level",700); v.put("ownerAccount",n); v.put("visible",1); v.put("sync_events",1);
     id=ContentUris.parseId(r.insert(cals,v));}
    Uri ev=Events.CONTENT_URI.buildUpon().appendQueryParameter(CalendarContract.CALLER_IS_SYNCADAPTER,"true").appendQueryParameter("account_name",n).appendQueryParameter("account_type",t).build();
    r.delete(ev,"calendar_id=?",new String[]{""+id});
    JSONArray a=new JSONArray(json);
    for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i); ContentValues v=new ContentValues();
     long s=o.getLong("s"),dur=o.getLong("dur");
     v.put("calendar_id",id); v.put("title",o.getString("t")); v.put("dtstart",s); v.put("eventLocation",o.optString("loc")); v.put("description",o.optString("d")); v.put("eventTimezone",TimeZone.getDefault().getID());
     if(o.has("rule")){v.put("rrule",o.getString("rule"));v.put("duration","PT"+dur+"S");} else v.put("dtend",s+dur*1000);
     Uri made=r.insert(Events.CONTENT_URI,v); int rem=o.optInt("rem",-1);
     if(made!=null&&rem>=0){ContentValues m=new ContentValues();m.put("event_id",ContentUris.parseId(made));m.put("minutes",rem);m.put("method",1);r.insert(Reminders.CONTENT_URI,m);}}
    return true;
   }catch(Exception e){return false;}
  }
  @JavascriptInterface public void start(String meta,String label,boolean pomo){
   prefs(Main.this).edit().clear().putBoolean("on",true).putBoolean("run",true).putBoolean("pomo",pomo).putString("meta",meta).putString("label",label).putLong("since",System.currentTimeMillis()).apply();
   show(Main.this);}
  @JavascriptInterface public void act(String a){
   SharedPreferences p=prefs(Main.this); long el=elapsed(p);
   if(a.equals("clear"))p.edit().clear().apply();
   else if(a.equals("done"))p.edit().putLong("acc",el).putBoolean("run",false).putBoolean("done",true).apply();
   else p.edit().putLong("acc",el).putBoolean("run",!p.getBoolean("run",false)).putLong("since",System.currentTimeMillis()).apply();
   show(Main.this);}
  @JavascriptInterface public String state(){
   SharedPreferences p=prefs(Main.this); long el=elapsed(p),pos=el%C; boolean pomo=p.getBoolean("pomo",false),rest=pomo&&pos>=W;
   try{return new JSONObject().put("on",p.getBoolean("on",false)).put("running",p.getBoolean("run",false)).put("done",p.getBoolean("done",false))
    .put("pomo",pomo).put("rest",rest).put("meta",p.getString("meta","{}")).put("acc",pomo?el/C*W+Math.min(pos,W):el).put("left",rest?C-pos:W-pos).toString();}
   catch(JSONException e){return "{}";}}
 }

 static SharedPreferences prefs(Context c){return c.getSharedPreferences("timer",0);}
 static long elapsed(SharedPreferences p){return p.getLong("acc",0)+(p.getBoolean("run",false)?System.currentTimeMillis()-p.getLong("since",0):0);}
 static Notification.Builder note(Context c,String ch,int level){
  c.getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel(ch,ch,level));
  return new Notification.Builder(c,ch).setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
   .setContentIntent(PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE));}
 static void show(Context c){
  SharedPreferences p=prefs(c); NotificationManager nm=c.getSystemService(NotificationManager.class); AlarmManager am=c.getSystemService(AlarmManager.class);
  PendingIntent next=PendingIntent.getBroadcast(c,0,new Intent(c,Alarm.class),PendingIntent.FLAG_IMMUTABLE); am.cancel(next);
  if(!p.getBoolean("on",false)||p.getBoolean("done",false)){nm.cancel(1);return;}
  long now=System.currentTimeMillis(),el=elapsed(p),pos=el%C; boolean pomo=p.getBoolean("pomo",false),run=p.getBoolean("run",false),rest=pomo&&pos>=W;
  long left=rest?C-pos:W-pos;
  Notification.Builder b=note(c,"Study timer",2).setContentTitle(p.getString("label","Study")).setContentText(!run?"Paused":rest?"Break":"Focus").setOngoing(true);
  if(run){b.setUsesChronometer(true).setWhen(pomo?now+left:now-el).setChronometerCountDown(pomo);
   if(pomo)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,now+left+500,next);}
  nm.notify(1,b.build());}
 static SharedPreferences prefs(Context c,String n){return c.getSharedPreferences(n,0);}
 static void schedule(Context c){try{
  AlarmManager am=c.getSystemService(AlarmManager.class); JSONArray a=new JSONArray(prefs(c,"remind").getString("j","[]"));
  for(int i=0;i<60;i++){Intent in=new Intent(c,Alarm.class); JSONObject o=i<a.length()?a.getJSONObject(i):null;
   if(o!=null)in.putExtra("title",o.getString("title")).putExtra("text",o.getString("text"));
   PendingIntent p=PendingIntent.getBroadcast(c,100+i,in,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT); am.cancel(p);
   if(o!=null&&o.getLong("at")>System.currentTimeMillis())am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,o.getLong("at"),p);}
 }catch(JSONException e){}}
 public static class Widget extends android.appwidget.AppWidgetProvider{
  @Override public void onUpdate(Context c,android.appwidget.AppWidgetManager m,int[] ids){draw(c);}
  static String first(JSONArray a,String none){for(int i=0;a!=null&&i<a.length();i++){JSONArray x=a.optJSONArray(i); if(x.optLong(0)>System.currentTimeMillis())return x.optString(1);} return none;}
  static void draw(Context c){try{
   JSONObject o=new JSONObject(prefs(c,"widget").getString("j","{}")); String k=c.getPackageName();
   android.widget.RemoteViews v=new android.widget.RemoteViews(k,c.getResources().getIdentifier("widget","layout",k));
   int box=c.getResources().getIdentifier("box","id",k);
   v.setTextViewText(c.getResources().getIdentifier("line1","id",k),"Class: "+first(o.optJSONArray("c"),"none soon"));
   v.setTextViewText(c.getResources().getIdentifier("line2","id",k),"Due: "+first(o.optJSONArray("d"),"nothing"));
   v.setOnClickPendingIntent(box,PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE));
   android.appwidget.AppWidgetManager.getInstance(c).updateAppWidget(new ComponentName(c,Widget.class),v);
  }catch(Exception e){}}}
 public static class Alarm extends BroadcastReceiver{
  @Override public void onReceive(Context c,Intent i){
   if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())){schedule(c);return;}
   String title=i.getStringExtra("title");
   if(title!=null){c.getSystemService(NotificationManager.class).notify(title.hashCode(),note(c,"Deadline reminders",4).setContentTitle(title).setContentText(i.getStringExtra("text")).setAutoCancel(true).build());Widget.draw(c);return;}
   boolean rest=elapsed(prefs(c))%C>=W;
   c.getSystemService(NotificationManager.class).notify(2,note(c,"Timer alerts",4).setContentTitle(rest?"Break time":"Back to focus").setAutoCancel(true).build());
   show(c);}}
}
