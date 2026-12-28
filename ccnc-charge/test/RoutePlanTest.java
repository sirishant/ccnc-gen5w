import dev.ccnc.common.RoutePlan;
import static dev.ccnc.common.RoutePlan.*;
import java.io.*;
import java.util.*;

public class RoutePlanTest {
    static byte[] hex(String s) {
        byte[] b = new byte[s.length()/2];
        for (int i=0;i<b.length;i++) b[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);
        return b;
    }
    static String display(RoutePlan plan,long now) {
        return Arrays.toString(plan.home(now,70,75,true,false));
    }
    static void check(boolean good) { if (!good) throw new AssertionError(); }
    public static void main(String[] paths) throws Exception {
        RoutePlan plan = new RoutePlan();
        int[] data={140000,1,4740,36480,60000,892,250,66,9480,24648,120000,1195,284200,17640,
                14220,-1,-1,-1,461000,30720};
        plan.energy(data,47400,1000);
        String[] home=plan.home(1000,70,75,true,false);
        int a=HEADER,mid=a+ROW,d=mid+ROW;
        check(home.length==HEADER+3*ROW && home[a+ARRIVE].equals("10%") && home[a+LEAVE].equals("77%"));
        check(home[mid+ARRIVE].equals("20%") && home[mid+LEAVE].equals("52%") && home[mid+TIME].equals("20 min"));
        check(home[mid+POWER].equals("120 kW") && home[mid+DETAIL].contains("284.2 km"));
        check(home[d+NAME].equals("Destination") && home[d+ARRIVE].equals("30%") && home[d+LEAVE].isEmpty());
        check(home[RANGE].equals("140") && plan.home(1000,70,75,true,true)[RANGE].equals("87"));
        check(home[NOTE].contains("Above limit") && home[a+POWER].equals("60 kW"));
        check(Arrays.equals(Arrays.copyOf(home,HEADING),plan.dc(1000,70,75)));
        check(home[DC_TITLE].isEmpty() && home[DC_NOTE].equals("Departure target exceeds charge limit"));
        check(departureTarget(home)==77 && home[a+TIME].equals("15 min"));
        check(plan.home(1000,70,80,true,false)[NOTE].equals("+7 pts"));
        check(plan.home(1000,77,80,false,true)[DC_TITLE].isEmpty());
        check(plan.home(1000,77,80,false,true)[NOTE].equals("Estimate may vary"));
        check(plan.dc(1000,76,80)[DC_TITLE].isEmpty());
        check(home[HEADING].equals("Route overview"));
        check(plan.dc(1000,76,80)[DC_NOTE].equals("Departure target 77%"));
        check(plan.dc(1000,77,77)[DC_NOTE].equals("Charge limit reached"));
        check(plan.dc(1000,78,-1)[DC_NOTE].equals("Still charging"));
        check(plan.dc(1000,78,100)[DC_NOTE].equals("Charging continues to 100%"));
        check(departureTarget(plan.home(1000,70,80,false,false))==-1);
        for (String invalid : new String[]{"Time to 80%", null, "", "0", "-1", "101", "72%"})
            check(departureTarget(new String[]{"","",invalid})==-1);
        check(plan.dc(1000,77,80)[DC_TITLE].equals("Ready to leave"));
        check(plan.dc(1000,78,80)[DC_NOTE].equals("Charging continues to 80%"));
        check(plan.dc(1000,-1,80)==null && plan.dc(1000,101,80)==null && plan.dc(31001,90,80)==null);
        check(display(plan,31001).equals("null"));
        for (int[] bad:new int[][]{null,new int[0],{140000,1,60000,36480,60000,892,250,66},
                {140000,7,1000,36480,60000,892,250,66}}) {
            plan.energy(bad,47400,32000);
            check(display(plan,32000).equals("null"));
        }
        byte[] station=hex("120d120b08809d0210e0d40318fc06");
        plan.stock(0x8006,station,47400,50000);
        check(display(plan,50000).contains("77%") && plan.dc(50000,99,100)==null);
        plan.energy(data,47400,50001);
        check(!display(plan,50001).contains("10%")); // one waypoint cannot consume three arrivals
        byte[] many=hex("120d120b08809d0210e0d40318fc06120d120b08c8c00110c0a90718ab091200");
        plan.stock(0x8006,many,47400,50001);
        check(display(plan,50001).contains("10%"));
        plan.energy(null,47400,50001);
        check(!display(plan,50001).contains("10%"));
        plan.stock(0x8007,hex("12070a0308fa011842"),47400,50002);
        check(plan.home(50002,70,80,true,false)[NOTE].equals("+7 pts"));
        check(plan.dc(50002,77,80)[DC_TITLE].equals("Ready to leave"));
        check(display(plan,80003).equals("null"));
        plan.stock(0x8006,station,-1,81000);
        check(display(plan,81000).contains("36.5 kWh"));
        plan.stock(0x8006,hex("1200"+"120d120b08809d0210e0d40318fc06"),47400,82000);
        home=plan.home(82000,90,100,true,false);
        check(home[a+LEAVE].isEmpty() && home[mid+LEAVE].equals("77%"));
        plan.stock(0x8007,hex("12070a0308fa011842"),47400,82001);
        check(plan.dc(82001,90,100)==null);
        plan.stock(0x8006,hex("1208120608001080b518"),47400,83000);
        check(display(plan,83000).equals("null"));
        plan.stock(0x8006,station,47400,84000);
        plan.stock(0x8006,hex("12ff"),47400,84001);
        check(display(plan,84001).equals("null"));
        byte[] two=hex("120d120b08809d0210e0d40318fc061200");
        int[] forecast={140000,1,4740,36480,60000,892,250,66,9480,-1,-1,-1,-1,-1};
        plan.energy(forecast,47400,85000);
        plan.stock(0x8006,two,47400,85010);
        check(display(plan,85010).contains("10%"));
        forecast[3]=36481;
        plan.energy(forecast,47400,86000);
        check(!display(plan,86000).contains("10%"));
        two[5]=(byte)0x81;
        plan.stock(0x8006,two,47400,86010);
        check(display(plan,86010).contains("10%"));
        forecast[8]=-1;
        plan.energy(forecast,47400,87000);
        check(display(plan,87000).contains("10%") && plan.home(87000,70,75,true,false)[mid+ARRIVE].isEmpty());
        forecast[3]=36480;
        plan.energy(forecast,47400,88000);
        two[5]=(byte)0x80;
        plan.stock(0x8006,two,47400,90001);
        check(!display(plan,90001).contains("10%"));
        plan.stock(0x8007,hex("12070a0308fa011842"),47400,90002);
        home=plan.home(90002,70,75,true,false);
        check(home[a+DETAIL].contains("0.3 km") && home[a+LEAVE].equals("77%") && home[a+TIME].equals("15 min"));
        check(home.length==HEADER+2*ROW && home[RANGE].isEmpty() && home[a+ARRIVE].isEmpty());
        check(home[HEADING].equals("Route overview") && home[mid+NAME].equals("Destination"));
        plan.clear();
        // Restart at 7.9 seconds. Repeated state messages must not renew the forecast.
        forecast[8]=9480;
        for (long age : new long[]{7900,30000,60000,90000,90001}) {
            plan.route(two,47400,100000+age,forecast,100000);
            check(display(plan,100000+age).contains("10%") == (age <= 90000));
        }
        plan.clear();
        plan.route(two,47400,200000,forecast,100000);
        check(!display(plan,200000).contains("10%"));
        plan.clear();
        forecast[3]++;
        plan.route(two,47400,201000,forecast,200000);
        check(!display(plan,201000).contains("10%"));
        plan.clear();
        int[] large=new int[2+32*6];
        Arrays.fill(large,-1);
        for(int j=0; j<32; j++) large[2+6*j]=j*474;
        plan.energy(large,47400,220000);
        home=plan.home(220001,55,90,false,false);
        check(home.length==HEADER+32*ROW && home[HEADER+31*ROW+ARRIVE].equals("31%"));
        check(home[RANGE].isEmpty() && home[HEADER+ARRIVE].equals("0%"));
        plan.clear();
        plan.energy(Arrays.copyOf(large,large.length+6),47400,220002);
        check(plan.home(220002,55,90,false,false)==null);
        plan.clear();
        int[] near=data.clone();
        near[6]=501;
        plan.energy(near,47400,230000);
        check(plan.dc(230000,90,80)==null);
        plan.clear();
        near[6]=500;
        plan.energy(near,47400,230001);
        check(plan.dc(230001,90,80)[DC_TITLE].equals("Ready to leave"));
        near[3]++;
        plan.energy(near,47400,230002);
        check(plan.dc(230002,90,80)==null);
        plan.clear();
        check(plan.dc(230003,90,80)==null);
        Random random = new Random(13);
        for (int i=0;i<5000;i++) {
            byte[] b = new byte[random.nextInt(1024)];
            random.nextBytes(b);
            plan.stock(0x8006,b,47400,i);
        }
        for (String path:paths) {
            int n=0,seen=0;
            boolean positions=path.contains("positions");
            BufferedReader file=new BufferedReader(new FileReader(path));
            for(String s;(s=file.readLine())!=null;) {
                if (positions) plan.stock(0x8006,station,47400,n);
                plan.stock(positions?0x8007:0x8006,hex(s.trim()),47400,n);
                String[] view=plan.home(n++,70,75,true,false);
                if (view!=null && (positions ? view[HEADER+DETAIL].contains("km") : !view[HEADER+LEAVE].isEmpty())) {
                    String t=Arrays.toString(view);
                    if (seen++==0) System.out.println(t);
                }
            }
            file.close();
            System.out.println("Replay "+n+" matched "+seen);
            if (path.contains("replay")||positions) check(seen>0);
        }
        System.out.println("RoutePlan tests OK");
    }
}
