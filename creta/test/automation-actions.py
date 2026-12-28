"""Run the production step dispatcher with counted service boundaries."""
from pathlib import Path
from subprocess import run
from tempfile import TemporaryDirectory

app = Path(__file__).resolve().parents[2] / "ccnc-automation"
src = app / "src/main/java/dev/ccnc/automation"
actions = (src / "Actions.java").read_text()
editor = (src / "EditorActivity.java").read_text()
main = (src / "MainActivity.java").read_text()
assert "AutomationPolicy.supports" not in editor + main + actions
assert "reverseTrigger" not in editor
assert "!Apps.projection(pkg) && Signals.parked(c) != 1" in actions
assert "Runner.reversing" in actions and "keepCarPlay" in actions
assert "IBCMService" in (src / "Windows.java").read_text()
code = """
package dev.ccnc.automation;
class Dispatcher {
    static class Context {}
    static class Bundle {}
    static class Model {
        static final int MAX_WAIT = 300;
        static class Step { String type, s = "demo"; int a = 1; Step(String type){this.type=type;} }
    }
    static int sent;
    static class Notice { static void show(Object... a){sent++;} }
    static class Log { static void w(Object... a) {throw new AssertionError();} }
    static class Store { static String TAG = "test"; }
    static class SystemClock { static void sleep(long t) {AutomationPolicy.allowed=false;} }
    static class AutomationPolicy {
        static boolean allowed=true;
        static boolean canRun(Context c){return allowed;}
    }
    static String side(String s, boolean b){return s;}
    static boolean on(int a){return a != 0;}
    static Result command(Object... a){sent++; return new Result(true,null);}
""" + ''.join('    static Result ' + name + '(Object... a){sent++; return new Result(true,null);}\n'
              for name in ['set','window','airflow','app','play','volume','source']) + actions[
    actions.index('    static final class Result'):actions.index('    /** An "if" step')
] + """
    public static void main(String[] args) {
        Context c = new Context();
        String[] steps={"set","window","airflow","app","play","volume","source","wheel","fan","ac","battery",
            "seat_heat","seat_vent","notice","climate","temp","defrost","sync","driver_only"};
        for(String s : steps) assert run(c,new Model.Step(s)).ok : s;
        assert sent == steps.length;
        assert !run(c,new Model.Step("unknown")).ok;
        assert run(c,new Model.Step("wait")).ok;
        for(String s : new String[]{"notice","source","app"}) assert !run(c,new Model.Step(s)).ok;
        assert sent == steps.length;
        assert run(c,new Model.Step("volume")).ok && sent==steps.length+1;
    }
}
"""
with TemporaryDirectory() as temp:
    path = Path(temp) / "Dispatcher.java"
    path.write_text(code)
    run(["javac", "-d", temp, str(path)], check=True)
    run(["java", "-ea", "-cp", temp, "dev.ccnc.automation.Dispatcher"], check=True)
print("PASS upstream step dispatch, camera protection after wait, audio during reverse")
