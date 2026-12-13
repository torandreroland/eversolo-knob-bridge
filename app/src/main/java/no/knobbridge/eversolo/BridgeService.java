package no.knobbridge.eversolo;

import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.IBinder;
import org.eclipse.paho.client.mqttv3.*;
import org.eclipse.paho.client.mqttv3.persist.MemoryPersistence;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

public final class BridgeService extends Service {
    static volatile String mqttStatus="Stopped", logStatus="Stopped";
    static final AtomicLong clockwise=new AtomicLong(), counterclockwise=new AtomicLong(), sent=new AtomicLong(), dropped=new AtomicLong();
    private Session session;
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onCreate(){super.onCreate(); getSystemService(NotificationManager.class).createNotificationChannel(new NotificationChannel("bridge","Knob bridge",NotificationManager.IMPORTANCE_LOW));}
    @Override public int onStartCommand(Intent intent,int flags,int startId){
        startForeground(1,notification());
        if(session!=null) session.stop();
        Config cfg=Config.load(this);
        try {cfg.validate(); if(checkSelfPermission("android.permission.READ_LOGS")!=PackageManager.PERMISSION_GRANTED) throw new IllegalStateException("READ_LOGS permission missing");}
        catch(Exception e){mqttStatus="Stopped";logStatus=e.getMessage();stopSelf();return START_NOT_STICKY;}
        session=new Session(cfg); session.start(); return START_STICKY;
    }
    private Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"bridge").setSmallIcon(no.knobbridge.eversolo.R.drawable.ic_knob).setContentTitle("Eversolo Knob Bridge").setContentText("Monitoring volume keys").setContentIntent(open).setOngoing(true).build();
    }
    @Override public void onDestroy(){if(session!=null)session.stop();mqttStatus="Stopped";logStatus="Stopped";super.onDestroy();}
    private static final class Session {
        final Config cfg;
        final BlockingQueue<LogEvent> queue=new ArrayBlockingQueue<>(64);
        volatile boolean active=true,connected=false;
        volatile Process process;
        volatile Thread reader, publisher;
        Session(Config cfg){this.cfg=cfg;}
        void start(){mqttStatus="Connecting…";logStatus="Starting…"; reader=new Thread(this::read,"knob-logcat");publisher=new Thread(this::publish,"knob-mqtt");reader.start();publisher.start();}
        void stop(){active=false;connected=false;Process p=process;if(p!=null)p.destroy();if(reader!=null)reader.interrupt();if(publisher!=null)publisher.interrupt();queue.clear();}
        void read(){
            while(active){
                long cutoff=System.currentTimeMillis();
                try {
                    Process p=new ProcessBuilder("logcat","-b","main","-b","system","-T","1","-v","threadtime","-v","epoch","-s","bob:V").redirectErrorStream(true).start();process=p;
                    if(!active){p.destroy();return;}
                    try(BufferedReader in=new BufferedReader(new InputStreamReader(p.getInputStream(),StandardCharsets.UTF_8))){
                        if(active)logStatus="Listening (turn knob to test)";
                        String line;
                        while(active && (line=in.readLine())!=null){
                            LogEvent e=LogEvent.parse(line);
                            if(e==null || e.time<cutoff || e.time>System.currentTimeMillis()+1000)continue;
                            if(e.direction.equals("clockwise"))clockwise.incrementAndGet();else counterclockwise.incrementAndGet();
                            logStatus="Receiving volume keys";
                            if(!connected || !queue.offer(e))dropped.incrementAndGet();
                        }
                    } finally {p.destroy();process=null;}
                    if(active)logStatus="Logcat exited; retrying";
                } catch(Exception e){if(active)logStatus="Logcat: "+e.getClass().getSimpleName();}
                pause(1500);
            }
        }
        void publish(){
            while(active){
                MqttClient client=null;
                try {
                    if(active)mqttStatus="Connecting…";
                    client=new MqttClient(cfg.uri(),cfg.id+java.util.UUID.randomUUID().toString().substring(0,4),new MemoryPersistence());client.setTimeToWait(4000);
                    MqttConnectOptions options=new MqttConnectOptions();options.setMqttVersion(MqttConnectOptions.MQTT_VERSION_3_1_1);options.setCleanSession(true);options.setConnectionTimeout(5);options.setKeepAliveInterval(20);options.setAutomaticReconnect(false);
                    if(cfg.tls)options.setHttpsHostnameVerificationEnabled(true);
                    if(!cfg.user.isEmpty()){options.setUserName(cfg.user);options.setPassword(cfg.password.toCharArray());}
                    client.connect(options);
                    if(!active)break;
                    if(cfg.discovery) discovery(client); else clearDiscovery(client);
                    if(!active)break;
                    queue.clear();connected=true;mqttStatus="Connected";
                    while(active && client.isConnected()){
                        LogEvent e=queue.poll(500,TimeUnit.MILLISECONDS);
                        if(e==null)continue;
                        if(!active || System.currentTimeMillis()-e.time>1500){dropped.incrementAndGet();continue;}
                        try{client.publish(cfg.topic,e.direction.getBytes(StandardCharsets.UTF_8),0,false);sent.incrementAndGet();}
                        catch(MqttException ex){dropped.incrementAndGet();throw ex;}
                    }
                }catch(Exception e){if(active)mqttStatus="Disconnected: "+(e instanceof MqttException?"MQTT error "+((MqttException)e).getReasonCode():e.getClass().getSimpleName());}
                finally{connected=false;dropped.addAndGet(queue.size());queue.clear();if(client!=null){try{client.disconnectForcibly(0,1000);}catch(Exception ignored){}try{client.close(true);}catch(Exception ignored){}}}
                if(active){if(mqttStatus.equals("Connected"))mqttStatus="Disconnected; retrying";pause(3000);}
            }
        }
        String discoveryTopic(String direction){return "homeassistant/device_automation/"+cfg.id+"/"+direction+"/config";}
        void discovery(MqttClient c)throws Exception{
            for(String direction:new String[]{"clockwise","counterclockwise"}){
                JSONObject device=new JSONObject().put("identifiers",new org.json.JSONArray().put(cfg.id)).put("name","Eversolo Knob Bridge").put("manufacturer","Eversolo / custom bridge").put("model","DMP-A6");
                JSONObject payload=new JSONObject().put("automation_type","trigger").put("type","action").put("subtype",direction).put("topic",cfg.topic).put("payload",direction).put("device",device);
                c.publish(discoveryTopic(direction),payload.toString().getBytes(StandardCharsets.UTF_8),1,true);
            }
        }
        void clearDiscovery(MqttClient c){for(String direction:new String[]{"clockwise","counterclockwise"})try{c.publish(discoveryTopic(direction),new byte[0],1,true);}catch(Exception ignored){}}
        void pause(long ms){try{Thread.sleep(ms);}catch(InterruptedException ignored){}}
    }
}
