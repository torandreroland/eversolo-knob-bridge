package no.knobbridge.eversolo;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.UUID;

final class Config {
    static final String PREF = "bridge";
    static final String DEFAULT_TOPIC = "eversolo/dmp-a6/knob";
    final String host, user, password, topic, id;
    final int port;
    final boolean tls, boot, discovery;
    Config(String host, int port, String user, String password, String topic, boolean tls, boolean boot, boolean discovery, String id) {
        this.host=host; this.port=port; this.user=user; this.password=password; this.topic=topic; this.tls=tls; this.boot=boot; this.discovery=discovery; this.id=id;
    }
    static SharedPreferences prefs(Context c) { return c.getSharedPreferences(PREF, Context.MODE_PRIVATE); }
    static synchronized Config load(Context c) {
        SharedPreferences p=prefs(c);
        String id=p.getString("id", "");
        if(id.isEmpty()) { id="evknob-"+UUID.randomUUID().toString().substring(0,12); p.edit().putString("id",id).commit(); }
        return new Config(p.getString("host",""), p.getInt("port",1883),p.getString("user",""),p.getString("password",""),p.getString("topic",DEFAULT_TOPIC),p.getBoolean("tls",false),p.getBoolean("boot",true),p.getBoolean("discovery",true),id);
    }
    void save(Context c) {
        prefs(c).edit().putString("host",host).putInt("port",port).putString("user",user).putString("password",password).putString("topic",topic).putBoolean("tls",tls).putBoolean("boot",boot).putBoolean("discovery",discovery).commit();
    }
    String uri() { return (tls?"ssl":"tcp")+"://"+host+":"+port; }
    void validate() {
        if(!host.matches("(?:[A-Za-z0-9][A-Za-z0-9.-]*|\\[[0-9A-Fa-f:]+\\])")) throw new IllegalArgumentException("Enter a hostname, IPv4 address or bracketed IPv6 address (no URL scheme).");
        if(port<1 || port>65535) throw new IllegalArgumentException("Port must be 1–65535.");
        if(topic.isEmpty() || topic.contains("+") || topic.contains("#") || topic.indexOf(0)>=0 || topic.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>65535) throw new IllegalArgumentException("Enter a valid MQTT publish topic without wildcards.");
        if(user.isEmpty() && !password.isEmpty()) throw new IllegalArgumentException("A password requires a username.");
    }
}
