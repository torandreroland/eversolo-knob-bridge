package no.knobbridge.eversolo;
public final class LogEventTest {
    public static void main(String[] args){
        LogEvent e=LogEvent.parse("1760000000.123  504  777 V bob     : phone KEYCODE_VOLUME_UP");
        if(e==null || !e.direction.equals("clockwise") || e.time!=1760000000123L)throw new AssertionError("up");
        e=LogEvent.parse("1760000000.999999 504 777 V bob: phone KEYCODE_VOLUME_DOWN");
        if(e==null || !e.direction.equals("counterclockwise") || e.time!=1760000000999L)throw new AssertionError("down");
        for(String line:new String[]{"1760000000.123 504 777 V bob: interceptKeyBeforeDispatching keyCode = 24","1760000000.123 504 777 V bob: phone KEYCODE_VOLUME_MUTE","1760000000.123 504 777 V other: phone KEYCODE_VOLUME_UP","--------- beginning of system"})if(LogEvent.parse(line)!=null)throw new AssertionError(line);
        System.out.println("Log parser tests passed");
    }
}
