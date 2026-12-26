package dev.ccnc.home;

public final class ConsumptionTest {
    public static void main(String[] args) {
        Consumption h = new Consumption();
        h.sample(0, 1, 100, 200, 100, 130);
        h.sample(1000, 1, 101, 210, 100, 145);
        h.sample(2000, 1, 101, 210, 100, 150); // services while stopped
        assert h.history().length == 0;
        h.sample(3000, 1, 104, 240, 100, 180);
        h.sample(4000, 1, 106, 300, 110, 235);
        assert h.tripMean() == 180 && h.tripTicks() == 5;
        h.sample(5000, 1, 109, 300, 160, 190);
        h.sample(6000, 1, 111, 300, 175, 175);
        assert h.history()[5] == -150 && h.history()[9] == -75 && h.tripMean() == 30;
        h.sample(7000, 1, 114, 330, 175, 205);
        h.sample(8000, 1, 117, 350, 175, 230);
        assert h.history().length == 16 && h.tripMean() == 53.125f;
        h.sample(9000, 1, 118, 0, 0, 0); // trip reset
        assert h.history().length == 16 && h.tripMean() == 53.125f;
        for (int i = 0; i < 107; i++) h.sample(10000 + 1000*i, 2, 500 + i, i*i, 0, i*i);
        assert h.history().length == 105 && h.history()[0] == 30;
        assert h.tripMean() == 1070;
        h.sample(200000, 2, 607, 12000, 0, 12000);
        assert h.history().length == 105; // long gap preserves history
        h.sample(201000, 2, 0xffffff, 0, 0, 0);
        assert h.history().length == 105;
        h.endTrip();
        assert h.history().length == 105 && Float.isNaN(h.tripMean());
    }
}
