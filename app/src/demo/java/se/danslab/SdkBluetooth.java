package se.danslab;
import android.app.Activity;
final class SdkBluetooth implements ToyBridge {
    SdkBluetooth(Activity activity) {}
    public boolean available() { return false; }
    public void scan(String token, Events listener) {
        listener.status("Bluetooth-styrning kräver Lovenses officiella SDK. Se README.");
        listener.ready(false);
    }
    public void connect(String device) {}
    public void manual(int level) {}
    public void stop() {}
    public void close() {}
}
