package se.danslab;
import android.app.Activity;
interface ToyBridge {
    interface Events {
        void status(String message);
        void device(String id, String label);
        void ready(boolean ready);
    }
    void scan(String token, Events listener);
    void connect(String id);
    void manual(int level);
    void stop();
    void close();
    boolean available();
    static ToyBridge create(Activity activity) { return new SdkBluetooth(activity); }
}
