package br.com.s22gamepad;

import android.os.Binder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;
import java.lang.reflect.Method;

/*
 * This service is started by Shizuku as UID 2000 (shell).
 * Binder transaction 16777115 is reserved by Shizuku for destroy().
 */
public class RemoteInputService extends Binder {
    private static final String DESCRIPTOR = "br.com.s22gamepad.RemoteInputService";
    private static final int DISPLAY_ID = 9;
    private Object inputManager;
    private Method injectMethod;

    public RemoteInputService() {
        attachInterface(null, DESCRIPTOR);
        try {
            Class<?> c = Class.forName("android.hardware.input.InputManagerGlobal");
            inputManager = c.getMethod("getInstance").invoke(null);
            injectMethod = c.getMethod("injectInputEvent", InputEvent.class, int.class);
        } catch (Throwable ignored) { }
    }

    private void inject(InputEvent event) throws Exception {
        if (inputManager == null || injectMethod == null) throw new Exception("InputManager indisponível");
        try {
            event.getClass().getMethod("setDisplayId", int.class).invoke(event, DISPLAY_ID);
        } catch (Throwable ignored) { }
        injectMethod.invoke(inputManager, event, 0);
    }

    @Override
    protected boolean onTransact(int code, Parcel data, Parcel reply, int flags) throws RemoteException {
        if (code == INTERFACE_TRANSACTION) {
            reply.writeString(DESCRIPTOR);
            return true;
        }
        if (code == 16777115) {
            System.exit(0);
            return true;
        }
        data.enforceInterface(DESCRIPTOR);
        try {
            if (code == 1) {
                int keyCode = data.readInt();
                boolean down = data.readInt() != 0;
                long now = SystemClock.uptimeMillis();
                KeyEvent event = new KeyEvent(now, now,
                        down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                        keyCode, 0, 0, KeyCharacterMapCompat.VIRTUAL_KEYBOARD,
                        0, 0, InputDevice.SOURCE_GAMEPAD);
                inject(event);
                reply.writeNoException();
                return true;
            } else if (code == 2) {
                float x = data.readFloat();
                float y = data.readFloat();
                int stick = data.readInt();
                sendStick(x, y, stick);
                reply.writeNoException();
                return true;
            } else if (code == 3) {
                int axis = data.readInt();
                float value = data.readFloat();
                sendTrigger(axis, value);
                reply.writeNoException();
                return true;
            }
        } catch (Throwable t) {
            reply.writeException(new RuntimeException(t.getMessage()));
            return true;
        }
        return super.onTransact(code, data, reply, flags);
    }

    private void sendStick(float x, float y, int stick) throws Exception {
        long now = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[1];
        pp[0] = new MotionEvent.PointerProperties();
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_UNKNOWN;
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[1];
        pc[0] = new MotionEvent.PointerCoords();
        pc[0].setAxisValue(MotionEvent.AXIS_X, x);
        pc[0].setAxisValue(MotionEvent.AXIS_Y, y);
        if (stick == 1) {
            pc[0].setAxisValue(MotionEvent.AXIS_RX, x);
            pc[0].setAxisValue(MotionEvent.AXIS_RY, y);
        }
        MotionEvent ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE,
                1, pp, pc, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_JOYSTICK, 0);
        inject(ev);
        ev.recycle();
    }

    private void sendTrigger(int axis, float value) throws Exception {
        long now = SystemClock.uptimeMillis();
        MotionEvent.PointerProperties[] pp = new MotionEvent.PointerProperties[1];
        pp[0] = new MotionEvent.PointerProperties();
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_UNKNOWN;
        MotionEvent.PointerCoords[] pc = new MotionEvent.PointerCoords[1];
        pc[0] = new MotionEvent.PointerCoords();
        pc[0].setAxisValue(axis == 0 ? MotionEvent.AXIS_LTRIGGER : MotionEvent.AXIS_RTRIGGER, value);
        MotionEvent ev = MotionEvent.obtain(now, now, MotionEvent.ACTION_MOVE,
                1, pp, pc, 0, 0, 1f, 1f, 0, 0,
                InputDevice.SOURCE_JOYSTICK, 0);
        inject(ev);
        ev.recycle();
    }
}
