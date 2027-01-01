package com.alialamin.gpaplanner;
import android.app.*; import android.content.*; import android.database.Cursor; import android.net.Uri; import android.os.*;
import android.provider.CalendarContract; import android.provider.CalendarContract.*; import android.webkit.*;
import org.json.*; import java.io.*; import java.util.TimeZone;

public class Main extends Activity {
 static final long W=25*60000L, C=35*60000L;
 String act=""; WebView web; String tag="",shared=""; ValueCallback<Uri[]> pick; String pending;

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
  readAct(getIntent()); if("android.appwidget.action.APPWIDGET_CONFIGURE".equals(getIntent().getAction()))act="cfg"; readTag(getIntent()); readText(getIntent()); web.loadUrl("https://appassets.local/index.html");
 }
 void readText(Intent i){CharSequence x=i.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT); if(x==null)x=i.getCharSequenceExtra(Intent.EXTRA_TEXT); if(x!=null)shared=x.toString();}
 void readAct(Intent i){String a=i.getStringExtra("act"); if(a!=null){act=a; i.removeExtra("act");}}
 void readTag(Intent i){ android.nfc.Tag t=i.getParcelableExtra(android.nfc.NfcAdapter.EXTRA_TAG); if(t==null)return;
  StringBuilder s=new StringBuilder(); for(byte x:t.getId())s.append(String.format("%02X",x)); tag=s.toString(); }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i); readAct(i); if("android.appwidget.action.APPWIDGET_CONFIGURE".equals(i.getAction()))act="cfg"; if(!act.isEmpty()){web.evaluateJavascript("window.onWidget&&onWidget("+JSONObject.quote(act)+")",null); act="";} readTag(i); readText(i); if(!shared.isEmpty())web.evaluateJavascript("window.onShared&&onShared()",null); if(!tag.isEmpty()){web.evaluateJavascript("window.onTag&&onTag('"+tag+"')",null); tag="";}}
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
  @JavascriptInterface public String takeAct(){String a=act; act=""; return a;}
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
  @JavascriptInterface public boolean pinShortcut(String name,String data){try{android.content.pm.ShortcutManager sm=Main.this.getSystemService(android.content.pm.ShortcutManager.class); if(!sm.isRequestPinShortcutSupported())return false;
   byte[] b=android.util.Base64.decode(data.substring(data.indexOf(',')+1),0);
   sm.requestPinShortcut(new android.content.pm.ShortcutInfo.Builder(Main.this,"u"+System.currentTimeMillis()).setShortLabel(name).setIcon(android.graphics.drawable.Icon.createWithBitmap(android.graphics.BitmapFactory.decodeByteArray(b,0,b.length))).setIntent(new Intent(Main.this,Main.class).setAction(Intent.ACTION_MAIN)).build(),null); return true;}catch(Exception e){return false;}}
  @JavascriptInterface public void start(String meta,String label,boolean pomo){
   runOnUiThread(()->{if(android.os.Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},3);});
   prefs(Main.this).edit().clear().putBoolean("on",true).putBoolean("run",true).putBoolean("pomo",pomo).putString("meta",meta).putString("label",label).putLong("since",System.currentTimeMillis()).apply();
   show(Main.this); Widget.draw(Main.this);}
  @JavascriptInterface public void act(String a){
   SharedPreferences p=prefs(Main.this); long el=elapsed(p);
   if(a.equals("clear"))p.edit().clear().apply();
   else if(a.equals("done"))p.edit().putLong("acc",el).putBoolean("run",false).putBoolean("done",true).apply();
   else p.edit().putLong("acc",el).putBoolean("run",!p.getBoolean("run",false)).putLong("since",System.currentTimeMillis()).apply();
   show(Main.this); Widget.draw(Main.this);}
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
   if(pomo){if(android.os.Build.VERSION.SDK_INT<31||am.canScheduleExactAlarms())am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,now+left+500,next);else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,now+left+500,next);}}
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
  String type(){return "today";}
  @Override public void onUpdate(Context c,android.appwidget.AppWidgetManager m,int[] ids){draw(c);}
  static final Class<?>[] ALL={Widget.class,W2.class,W3.class,W4.class,W5.class,W6.class,W7.class};
  static final String[] KEY={"today","dead","timer","gpa","note","course","dash"};
  static int id(Context c,String n,String t){return c.getResources().getIdentifier(n,t,c.getPackageName());}
  static JSONObject data(Context c,String k){try{return new JSONObject(prefs(c,"widget").getString("j","{}")).optJSONObject(k);}catch(JSONException e){return null;}}
  static int accent(Context c,String hex){try{if(hex!=null&&!hex.isEmpty())return android.graphics.Color.parseColor(hex);}catch(Exception e){} return Build.VERSION.SDK_INT>=31?c.getColor(android.R.color.system_accent1_600):0xFF6750A4;}
  static void paint(Context c,android.widget.RemoteViews v,String img,String look,int col){int i=id(c,img,"id");
   v.setImageViewResource(i,id(c,look.equals("outline")?"line":"fill","drawable")); v.setInt(i,"setColorFilter",col); v.setInt(i,"setImageAlpha",look.equals("see")?110:255);}
  static void draw(Context c){android.appwidget.AppWidgetManager m=android.appwidget.AppWidgetManager.getInstance(c);
   for(int n=0;n<ALL.length;n++){int[] ids=m.getAppWidgetIds(new ComponentName(c,ALL[n]));
    for(int w:ids){JSONObject o=data(c,KEY[n]); android.widget.RemoteViews v=new android.widget.RemoteViews(c.getPackageName(),id(c,"widget","layout"));
     String look=o==null?"solid":o.optString("look","solid"); int col=accent(c,o==null?"":o.optString("color"));
     paint(c,v,"bg",look,col); v.setTextViewText(id(c,"title","id"),o==null?"Open the app once":o.optString("title"));
     v.setTextColor(id(c,"title","id"),look.equals("outline")?col:0xFFFFFFFF);
     SharedPreferences t=prefs(c); boolean run=KEY[n].equals("timer")&&t.getBoolean("on",false)&&!t.getBoolean("done",false);
     v.setViewVisibility(id(c,"clock","id"),run?0:8);
     if(run)v.setChronometer(id(c,"clock","id"),SystemClock.elapsedRealtime()-elapsed(t),null,t.getBoolean("run",false));
     Intent s=new Intent(c,Rows.class).putExtra("k",KEY[n]); s.setData(Uri.parse("rows://"+KEY[n]));
     v.setRemoteAdapter(id(c,"list","id"),s);
     Intent open=new Intent(c,Main.class).setAction("w."+KEY[n]);
     v.setPendingIntentTemplate(id(c,"list","id"),PendingIntent.getActivity(c,n,open,PendingIntent.FLAG_UPDATE_CURRENT|(Build.VERSION.SDK_INT>=31?PendingIntent.FLAG_MUTABLE:0)));
     v.setOnClickPendingIntent(id(c,"title","id"),PendingIntent.getActivity(c,20+n,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE));
     m.updateAppWidget(w,v); m.notifyAppWidgetViewDataChanged(w,id(c,"list","id"));}}}
 }
 public static class W2 extends Widget{} public static class W3 extends Widget{} public static class W4 extends Widget{}
 public static class W5 extends Widget{} public static class W6 extends Widget{} public static class W7 extends Widget{}
 public static class Rows extends android.widget.RemoteViewsService{
  @Override public RemoteViewsFactory onGetViewFactory(Intent i){final Context c=getApplicationContext(); final String k=i.getStringExtra("k");
   return new RemoteViewsFactory(){
    java.util.List<JSONObject> rows=new java.util.ArrayList<>(); JSONObject o;
    public void onCreate(){} public void onDestroy(){}
    public void onDataSetChanged(){rows.clear(); o=Widget.data(c,k); JSONArray a=o==null?null:o.optJSONArray("rows"); long now=System.currentTimeMillis();
     java.util.Calendar end=java.util.Calendar.getInstance(); end.set(11,23); end.set(12,59);
     for(int n=0;a!=null&&n<a.length();n++){JSONObject r=a.optJSONObject(n); if(r.optInt("today")==1&&(r.optLong("en")<now||r.optLong("st")>end.getTimeInMillis()))continue; rows.add(r);}
     if(rows.isEmpty())try{rows.add(new JSONObject().put("t","Nothing right now"));}catch(JSONException e){}}
    public int getCount(){return rows.size();}
    public android.widget.RemoteViews getViewAt(int p){if(p>=rows.size())return null; JSONObject r=rows.get(p);
     android.widget.RemoteViews v=new android.widget.RemoteViews(c.getPackageName(),Widget.id(c,"row","layout"));
     String look=o==null?"solid":o.optString("look"),s=r.optString("s"),b=r.optString("b"); boolean small=o!=null&&o.optBoolean("dense"); long now=System.currentTimeMillis();
     int fg=look.equals("outline")?Widget.accent(c,r.optString("c",o==null?"":o.optString("color"))):0xFFFFFFFF;
     if(r.has("due")){long d=r.optLong("due")-now; s=(d<0?"Overdue":d<864e5?"In "+d/3600000+" h":"In "+d/86400000+" days")+(s.isEmpty()?"":" · "+s); if(d<864e5)fg=0xFFFFD180;}
     if(r.optLong("st")>0&&r.optLong("st")<=now&&r.optLong("en")>now)s="NOW · "+s;
     String[] ids={"t","s","b"},val={r.optString("t"),s,b};
     for(int x=0;x<3;x++){int id=Widget.id(c,ids[x],"id"); v.setTextViewText(id,val[x]); v.setTextColor(id,fg); v.setTextViewTextSize(id,2,(x==1?12:14)-(small?2:0)); v.setViewVisibility(id,val[x].isEmpty()?8:0);}
     v.setInt(Widget.id(c,"dot","id"),"setBackgroundColor",r.optString("c").isEmpty()?0:Widget.accent(c,r.optString("c")));
     int pad=small?2:10; v.setViewPadding(Widget.id(c,"row","id"),0,pad,0,pad);
     v.setOnClickFillInIntent(Widget.id(c,"row","id"),new Intent().putExtra("act",r.optString("a")));
     return v;}
    public android.widget.RemoteViews getLoadingView(){return null;} public int getViewTypeCount(){return 1;}
    public long getItemId(int p){return p;} public boolean hasStableIds(){return false;}
   };}}
 public static class Alarm extends BroadcastReceiver{
  @Override public void onReceive(Context c,Intent i){
   if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())){schedule(c);return;}
   String title=i.getStringExtra("title");
   if(title!=null){c.getSystemService(NotificationManager.class).notify(title.hashCode(),note(c,"Deadline reminders",4).setContentTitle(title).setContentText(i.getStringExtra("text")).setAutoCancel(true).build());Widget.draw(c);return;}
   boolean rest=elapsed(prefs(c))%C>=W;
   c.getSystemService(NotificationManager.class).notify(2,note(c,"Timer alerts",4).setContentTitle(rest?"Break time":"Back to focus").setAutoCancel(true).build());
   show(c);}}
}
