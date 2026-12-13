package no.knobbridge.eversolo;
import java.util.regex.Pattern;
import java.util.regex.Matcher;
final class LogEvent {
    // logcat -v epoch: seconds.fraction PID TID V bob: message
    private static final Pattern LINE=Pattern.compile("^\\s*(\\d+)\\.(\\d{1,9})\\s+\\d+\\s+\\d+\\s+V\\s+bob\\s*:\\s+phone KEYCODE_VOLUME_(UP|DOWN)\\s*$");
    final long time; final String direction;
    LogEvent(long time,String direction){this.time=time;this.direction=direction;}
    static LogEvent parse(String s) {
        Matcher m=LINE.matcher(s);
        if(!m.matches()) return null;
        try { long ms=Long.parseLong(m.group(1))*1000+Long.parseLong((m.group(2)+"000").substring(0,3)); return new LogEvent(ms,m.group(3).equals("UP")?"clockwise":"counterclockwise"); }
        catch(NumberFormatException e){return null;}
    }
}
