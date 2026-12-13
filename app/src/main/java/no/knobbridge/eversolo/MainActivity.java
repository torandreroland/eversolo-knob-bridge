package no.knobbridge.eversolo;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.view.View;
import android.view.WindowManager;
import android.widget.*;

public final class MainActivity extends Activity {
    private final Handler handler=new Handler(Looper.getMainLooper());
    private LinearLayout root;
    private EditText host,port,user,password,topic;
    private CheckBox tls,boot,discovery;
    private TextView permission,status,counts;
    private final Runnable refresh=new Runnable(){public void run(){updateStatus();handler.postDelayed(this,500);}};
    private int dp(int x){return Math.round(x*getResources().getDisplayMetrics().density);}
    @Override public void onCreate(Bundle state){
        super.onCreate(state);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(20),dp(16),dp(20),dp(24));root.setFocusableInTouchMode(true);scroll.addView(root);setContentView(scroll);
        text("Eversolo Knob Bridge",25,Color.WHITE);
        text(appVersion(),13,0xffb8c3ca);
        text("Control external volume over MQTT. Keep volume passthrough enabled.",14,0xffb8c3ca);
        permission=text("",14,0xffb8c3ca);status=text("",16,0xff80cbc4);counts=text("",14,0xffb8c3ca);
        text("MQTT broker",20,Color.WHITE);
        Config c=Config.load(this);
        host=field("Broker hostname or IP address",c.host,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_URI,"e.g. mqtt.example.local");
        port=field("Port",String.valueOf(c.port),InputType.TYPE_CLASS_NUMBER,"1883");
        user=field("Username (optional)",c.user,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,"");
        password=field("Password (optional)",c.password,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_VARIATION_PASSWORD,"");
        password.setSaveEnabled(false);
        topic=field("Publish topic",c.topic,InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS,Config.DEFAULT_TOPIC);
        tls=check("Use TLS (trusted server certificate)",c.tls);
        tls.setOnCheckedChangeListener((b,checked)->{String v=port.getText().toString().trim();if(checked&&v.equals("1883"))port.setText("8883");if(!checked&&v.equals("8883"))port.setText("1883");});
        boot=check("Start automatically after reboot",c.boot);
        discovery=check("Home Assistant MQTT discovery",c.discovery);
        button("Save & start bridge",v->saveStart());
        button("Stop bridge",v->{Config.prefs(this).edit().putBoolean("enabled",false).apply();stopService(new Intent(this,BridgeService.class));updateStatus();});
        button("Reset event counters",v->{BridgeService.clockwise.set(0);BridgeService.counterclockwise.set(0);BridgeService.sent.set(0);BridgeService.dropped.set(0);updateStatus();});
        text("First-time permission setup",18,Color.WHITE);
        TextView cmd=text("adb shell pm grant no.knobbridge.eversolo android.permission.READ_LOGS",13,0xffb8c3ca);cmd.setTextIsSelectable(true);
        text("Grant once using ADB, then start the bridge. Events are not retained or replayed after disconnection. This app cannot distinguish all remote volume commands from knob turns.",13,0xffb8c3ca);
        root.requestFocus();
    }
    @Override protected void onResume(){super.onResume();handler.removeCallbacks(refresh);handler.post(refresh);}
    @Override protected void onPause(){handler.removeCallbacks(refresh);super.onPause();}
    private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));root.addView(t);return t;}
    private EditText field(String label,String value,int type,String hint){text(label,13,0xffd7e0e5);EditText e=new EditText(this);e.setSingleLine(true);e.setInputType(type);e.setText(value);e.setHint(hint);e.setTextSize(16);root.addView(e,new LinearLayout.LayoutParams(-1,-2));return e;}
    private CheckBox check(String label,boolean value){CheckBox c=new CheckBox(this);c.setText(label);c.setChecked(value);root.addView(c);return c;}
    private void button(String title,View.OnClickListener action){Button b=new Button(this);b.setText(title);b.setAllCaps(false);b.setOnClickListener(action);root.addView(b,new LinearLayout.LayoutParams(-1,-2));}
    private String appVersion(){
        try {
            android.content.pm.PackageInfo info=getPackageManager().getPackageInfo(getPackageName(),0);
            long build=android.os.Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
            return "Version "+info.versionName+" (build "+build+")";
        } catch(PackageManager.NameNotFoundException e) {
            return "Version unavailable";
        }
    }
    private boolean allowed(){return checkSelfPermission("android.permission.READ_LOGS")==PackageManager.PERMISSION_GRANTED;}
    private void updateStatus(){permission.setText("System log access: "+(allowed()?"Granted":"Permission required"));permission.setTextColor(allowed()?0xff80cbc4:0xffffb074);status.setText("MQTT: "+BridgeService.mqttStatus+"\nLog monitor: "+BridgeService.logStatus);counts.setText("Clockwise: "+BridgeService.clockwise.get()+"   Counterclockwise: "+BridgeService.counterclockwise.get()+"\nPublished: "+BridgeService.sent.get()+"   Dropped: "+BridgeService.dropped.get());}
    private void saveStart(){
        try{
            Config c=new Config(host.getText().toString().trim(),Integer.parseInt(port.getText().toString().trim()),user.getText().toString(),password.getText().toString(),topic.getText().toString().trim(),tls.isChecked(),boot.isChecked(),discovery.isChecked(),Config.load(this).id);
            c.validate();c.save(this);
            if(!allowed()){Toast.makeText(this,"Settings saved. Grant READ_LOGS first.",Toast.LENGTH_LONG).show();return;}
            Config.prefs(this).edit().putBoolean("enabled",true).commit();
            startForegroundService(new Intent(this,BridgeService.class));
            ((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(root.getWindowToken(),0);
            root.requestFocus();
            Toast.makeText(this,"Settings saved; connecting",Toast.LENGTH_SHORT).show();
        }catch(NumberFormatException e){port.setError("Enter a numeric port");}catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}
    }
}
