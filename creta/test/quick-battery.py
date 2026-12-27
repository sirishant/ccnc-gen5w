"""Compile the production methods against synchronous stand-ins for Android."""
from pathlib import Path
from tempfile import TemporaryDirectory
import subprocess

root = Path(__file__).resolve().parents[2]
home = root / 'ccnc-home/src/main/java/dev/ccnc/home'
control = (home/'QuickControl.java').read_text()
battery = (home/'QuickBattery.java').read_text()
assert 'QuickBattery' not in control.split('static void install(Context c) {')[1].split('\n    }')[0]
assert control.count('QuickBattery.check(') == 1
assert 'if (used(W_BATTERY)) startBattery(); else QuickBattery.check(ctx, this);' in control.split('void load() {')[1].split('\n        }')[0]
assert control.count('panel.load();') == 1 and 'panel.load();' in control.split('boolean prepareOpen()')[1].split('\n    }')[0]
probe = battery[battery.index('    static boolean offered'):battery.index('    void start()')].replace('android.view.View','View')
src = """
class Test {
    static final String OFFERED="capability", TAG="log";
    static final int DONE=1, ANSWER_MS=4000;
    static class Context { Context getApplicationContext(){ return this; } }
    static class View { int refresh; void postInvalidate() { refresh++; } }
    static class Log { static void i(String t,String s){} }
    static class HomePrefs {
        boolean stored=true; int writes;
        static HomePrefs shared(Context c) { return prefs; }
        boolean getBoolean(String k, boolean def) { assert k.equals(OFFERED); return stored; }
        HomePrefs edit(){return this;}
        HomePrefs putBoolean(String k, boolean x){ stored=x; return this; }
        void apply(){writes++;}
    }
    static HomePrefs prefs = new HomePrefs();
    static class Bundle {
        int code; Boolean value;
        Bundle(int c, Boolean v){ code=c; value=v; }
        boolean containsKey(String key){ return key.equals("offered") && value!=null; }
        int getInt(String key){assert key.equals("code"); return code;}
        boolean getBoolean(String key){return value;}
    }
    static Runnable pending; static int reads; static Bundle reply;
    static boolean reject;
    static Test worker(){return service;}
    boolean post(Runnable r){if (reject) return false; assert pending==null; pending=r;return true;}
    static void finish(Bundle b) { reply=b; pending.run(); pending=null; }
    static Bundle ask(Context c,String cmd,boolean full,boolean temp,long timeout) {
        assert cmd.equals("ev.condition_status") && full && !temp && timeout==ANSWER_MS;
        reads++; return reply;
    }
    static Test service = new Test();
""" + probe + """
    public static void main(String[] args){
        Context c=new Context(); View v=new View();
        reject=true; check(c,v); reject=false;
        for (int j=0;j<12;j++) check(c,v);
        assert pending!=null && reads==0;
        finish(null); assert reads==1 && offered(c);
        check(c,v); finish(new Bundle(0,false)); assert offered(c);
        check(c,v); finish(new Bundle(1,null)); assert offered(c);
        check(c,v); finish(new Bundle(1,true)); assert offered(c);
        assert v.refresh==0 && prefs.writes==0;
        check(c,v); finish(new Bundle(1,false)); assert !offered(c);
        check(c,v); finish(new Bundle(1,true)); assert offered(c);
        assert prefs.writes==2 && reads==6 && v.refresh==2;
        System.out.println("PASS no boot query, single in-flight status, queue rejection recovery, unknown/failed answers preserved, refresh only on a capability change");
    }
}
"""
with TemporaryDirectory() as tmp:
    java=Path(tmp)/'Test.java'
    java.write_text(src)
    subprocess.run(['javac','--release','8',str(java)],check=True)
    subprocess.run(['java','-ea','-cp',tmp,'Test'],check=True)
