package com.xauusdpro99.session;

/** Maps schedule event IDs to explicit opt-in preferences. */
public final class SessionPreferencePolicy {
    private SessionPreferencePolicy(){}
    public static String keyFor(String id){
        if(id==null)return null;
        int separator=id.indexOf(':');
        if(separator<=0)return null;
        String name=id.substring(0,separator);
        switch(name){
            case "Sydney": return "session_sydney";
            case "Tokyo": return "session_tokyo";
            case "London": return "session_london";
            case "New York": return "session_new_york";
            default:
                String[] parts=name.split("–",-1);
                return parts.length==2&&!parts[0].equals(parts[1])&&known(parts[0])&&known(parts[1])?"session_overlap":null;
        }
    }
    private static boolean known(String name){
        return "Sydney".equals(name)||"Tokyo".equals(name)||"London".equals(name)||"New York".equals(name);
    }
}
