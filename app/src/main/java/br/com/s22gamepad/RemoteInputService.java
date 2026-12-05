
package br.com.s22gamepad;

import android.os.Binder;
import android.os.Parcel;
import android.os.RemoteException;
import android.os.SystemClock;
import android.util.Log;
import android.view.InputDevice;
import android.view.InputEvent;
import android.view.KeyEvent;
import android.view.MotionEvent;

import java.lang.reflect.Method;

public class RemoteInputService extends Binder {

    private static final String TAG = "S22Gamepad";
    private static final String DESCRIPTOR =
            "br.com.s22gamepad.RemoteInputService";
    private static final int DESTROY_TRANSACTION = 16777115;

    private Object inputManager;
    private Method injectMethod;
    private String initError = "Não inicializado";

private int findWirelessDisplayId() {
    try {
        Class<?> c = Class.forName(
                "android.hardware.display.DisplayManagerGlobal");

        Object manager = c.getMethod("getInstance").invoke(null);

        int[] ids = (int[]) c.getMethod("getDisplayIds")
                .invoke(manager);

        Method getInfo = c.getMethod("getDisplayInfo", int.class);

        for (int id : ids) {
            Object info = getInfo.invoke(manager, id);

            if (info == null) continue;

            int type = info.getClass()
                    .getField("type").getInt(info);

            if (type == 3) {
                Log.i(TAG, "Tela Wireless DeX encontrada: " + id);
                return id;
            }
        }

        throw new Exception("Tela Wireless DeX não encontrada");

    } catch (Throwable e) {
        throw new RuntimeException(
                "Falha ao detectar tela DeX: " + e);
    }
}

    public RemoteInputService() {
        attachInterface(null, DESCRIPTOR);

        try {
            Class<?> c = Class.forName(
                    "android.hardware.input.InputManagerGlobal");

            inputManager = c.getMethod("getInstance").invoke(null);

            injectMethod = c.getMethod(
                    "injectInputEvent",
                    InputEvent.class,
                    int.class
            );

            initError = null;
            Log.i(TAG, "InputManager inicializado");

        } catch (Throwable e) {
            initError = Log.getStackTraceString(e);
            Log.e(TAG, "Falha ao inicializar InputManager", e);
        }
    }

private void inject(InputEvent event) throws Exception {
    if (inputManager == null || injectMethod == null) {
        throw new Exception("InputManager indisponível: " + initError);
    }

    int displayId = findWirelessDisplayId();

    try {
        event.getClass()
                .getMethod("setDisplayId", int.class)
                .invoke(event, displayId);
    } catch (Throwable e) {
        Log.w(TAG, "Não foi possível definir Display ID", e);
    }

    injectMethod.invoke(inputManager, event, 0);
}
    @Override
    protected boolean onTransact(
            int code,
            Parcel data,
            Parcel reply,
            int flags
    ) throws RemoteException {

        if (code == INTERFACE_TRANSACTION) {
            reply.writeString(DESCRIPTOR);
            return true;
        }

        if (code == DESTROY_TRANSACTION) {
            android.os.Process.killProcess(
                    android.os.Process.myPid());
            return true;
        }

        data.enforceInterface(DESCRIPTOR);

        try {
            if (code == 1) {
                int keyCode = data.readInt();
                boolean down = data.readInt() != 0;

                long now = SystemClock.uptimeMillis();

                KeyEvent event = new KeyEvent(
                        now,
                        now,
                        down ? KeyEvent.ACTION_DOWN : KeyEvent.ACTION_UP,
                        keyCode,
                        0,
                        0,
                        KeyCharacterMapCompat.VIRTUAL_KEYBOARD,
                        0,
                        0,
                        InputDevice.SOURCE_GAMEPAD
                );

                inject(event);
                reply.writeNoException();
                return true;
            }

            if (code == 2) {
                float x = data.readFloat();
                float y = data.readFloat();
                int stick = data.readInt();

                sendStick(x, y, stick);
                reply.writeNoException();
                return true;
            }

            if (code == 3) {
                int axis = data.readInt();
                float value = data.readFloat();

                sendTrigger(axis, value);
                reply.writeNoException();
                return true;
            }

        } catch (Throwable e) {
            Log.e(TAG, "Erro na transação Binder " + code, e);
            reply.writeException(
                    new RuntimeException(Log.getStackTraceString(e)));
            return true;
        }

        return super.onTransact(code, data, reply, flags);
    }

    private void sendStick(float x, float y, int stick)
            throws Exception {

        long now = SystemClock.uptimeMillis();

        MotionEvent.PointerProperties[] pp =
                new MotionEvent.PointerProperties[1];

        pp[0] = new MotionEvent.PointerProperties();
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_UNKNOWN;

        MotionEvent.PointerCoords[] pc =
                new MotionEvent.PointerCoords[1];

        pc[0] = new MotionEvent.PointerCoords();

        if (stick == 0) {
            pc[0].setAxisValue(MotionEvent.AXIS_X, x);
            pc[0].setAxisValue(MotionEvent.AXIS_Y, y);
        } else {
            pc[0].setAxisValue(MotionEvent.AXIS_RX, x);
            pc[0].setAxisValue(MotionEvent.AXIS_RY, y);
        }

        MotionEvent ev = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_MOVE,
                1, pp, pc, 0, 0,
                1f, 1f, 0, 0,
                InputDevice.SOURCE_JOYSTICK, 0
        );

        try {
            inject(ev);
        } finally {
            ev.recycle();
        }
    }

    private void sendTrigger(int axis, float value)
            throws Exception {

        long now = SystemClock.uptimeMillis();

        MotionEvent.PointerProperties[] pp =
                new MotionEvent.PointerProperties[1];

        pp[0] = new MotionEvent.PointerProperties();
        pp[0].id = 0;
        pp[0].toolType = MotionEvent.TOOL_TYPE_UNKNOWN;

        MotionEvent.PointerCoords[] pc =
                new MotionEvent.PointerCoords[1];

        pc[0] = new MotionEvent.PointerCoords();

        pc[0].setAxisValue(
                axis == 0
                        ? MotionEvent.AXIS_LTRIGGER
                        : MotionEvent.AXIS_RTRIGGER,
                value
        );

        MotionEvent ev = MotionEvent.obtain(
                now, now, MotionEvent.ACTION_MOVE,
                1, pp, pc, 0, 0,
                1f, 1f, 0, 0,
                InputDevice.SOURCE_JOYSTICK, 0
        );

        try {
            inject(ev);
        } finally {
            ev.recycle();
        }
    }
}

