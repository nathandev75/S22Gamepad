
package br.com.s22gamepad;

import android.app.Activity;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.hardware.display.DisplayManager;
import android.view.Display;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.util.SparseIntArray;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.HashMap;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {

    private static final int REQ = 44;
    private static final String DESC =
            "br.com.s22gamepad.RemoteInputService";

    private IBinder remote;
    private PadView pad;

    private final Shizuku.UserServiceArgs args =
            new Shizuku.UserServiceArgs(
                    new ComponentName(
                            "br.com.s22gamepad",
                            "br.com.s22gamepad.RemoteInputService"))
                    .daemon(false)
                    .processNameSuffix("gamepad")
                    .tag("s22-gamepad")
                    .version(1);

    private final ServiceConnection connection =
            new ServiceConnection() {
        @Override
        public void onServiceConnected(
                ComponentName name, IBinder service) {
            remote = service;
            runOnUiThread(() ->
                    Toast.makeText(
                            MainActivity.this,
                            "Shizuku conectado",
                            Toast.LENGTH_SHORT).show());
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            remote = null;
        }
    };

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);

        getWindow().addFlags(
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        pad = new PadView();
        setContentView(pad);

        Shizuku.addRequestPermissionResultListener(
                (requestCode, grantResult) -> {
            if (requestCode == REQ
                    && grantResult == PackageManager.PERMISSION_GRANTED) {
                connectShizuku();
            }
        });

        if (Shizuku.pingBinder()
                && Shizuku.checkSelfPermission()
                == PackageManager.PERMISSION_GRANTED) {
            connectShizuku();
        }
    }

    private void connectShizuku() {
        if (!Shizuku.pingBinder()) {
            Toast.makeText(this,
                    "Inicie o Shizuku primeiro",
                    Toast.LENGTH_LONG).show();
            return;
        }

        if (Shizuku.checkSelfPermission()
                != PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(REQ);
            return;
        }

        Shizuku.bindUserService(args, connection);
    }

    @Override
    public void onRequestPermissionsResult(
            int requestCode,
            String[] permissions,
            int[] grantResults) {
        super.onRequestPermissionsResult(
                requestCode, permissions, grantResults);

        if (requestCode == REQ
                && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            connectShizuku();
        }
    }

    private void sendKey(int code, boolean down) {
        if (remote == null) return;

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();

        try {
            data.writeInterfaceToken(DESC);
            data.writeInt(code);
            data.writeInt(down ? 1 : 0);

            remote.transact(1, data, reply, 0);
            reply.readException();

        } catch (Exception e) {
            android.util.Log.e("S22Gamepad",
                    "Erro no botão " + code, e);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void sendStick(float x, float y, int stick) {
        if (remote == null) return;

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();

        try {
            data.writeInterfaceToken(DESC);
            data.writeFloat(x);
            data.writeFloat(y);
            data.writeInt(stick);

            remote.transact(2, data, reply, 0);
            reply.readException();

        } catch (Exception e) {
            android.util.Log.e("S22Gamepad",
                    "Erro no analógico", e);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void sendTrigger(int axis, float value) {
        if (remote == null) return;

        Parcel data = Parcel.obtain();
        Parcel reply = Parcel.obtain();

        try {
            data.writeInterfaceToken(DESC);
            data.writeInt(axis);
            data.writeFloat(value);

            remote.transact(3, data, reply, 0);
            reply.readException();

        } catch (Exception e) {
            android.util.Log.e("S22Gamepad",
                    "Erro no gatilho", e);
        } finally {
            data.recycle();
            reply.recycle();
        }
    }

    private void detectDisplay() {
        DisplayManager manager =
                getSystemService(DisplayManager.class);

        if (manager == null) {
            Toast.makeText(this, "DisplayManager indisponível",
                    Toast.LENGTH_LONG).show();
            return;
        }

        Display[] displays = manager.getDisplays();

        for (Display display : displays) {
            if (display.getDisplayId() != Display.DEFAULT_DISPLAY) {
                Toast.makeText(this,
                        "Tela externa: " + display.getName()
                        + " | ID: " + display.getDisplayId(),
                        Toast.LENGTH_LONG).show();
                return;
            }
        }

        Toast.makeText(this,
                "Nenhuma tela externa encontrada",
                Toast.LENGTH_LONG).show();
    }

    private class PadView extends View {

        private static final int BUTTON = 0;
        private static final int STICK = 1;
        private static final int TRIGGER = 2;
        private static final int ACTION = 3;

        private static final int CAMERA = -2;

        private static final int ACT_EDIT = 1;
        private static final int ACT_DISPLAY = 2;
        private static final int ACT_TOUCH = 3;
        private static final int ACT_MINUS = 4;
        private static final int ACT_RESET = 5;
        private static final int ACT_PLUS = 6;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private final SharedPreferences prefs =
                getSharedPreferences("layout_v2", MODE_PRIVATE);

        private final ArrayList<Control> controls =
                new ArrayList<>();

        private final SparseIntArray pointers =
                new SparseIntArray();

        private final HashMap<Integer, float[]> cameraPositions =
                new HashMap<>();

        private boolean editing = false;
        private boolean touchMode = false;

        private int selected = -1;

        private float leftX, leftY;
        private float rightX, rightY;

        private class Control {
            String name;
            int type;
            int code;

            float x, y, scale;
            float defaultX, defaultY;

            Control(String name, float x, float y,
                    int type, int code, float scale) {
                this.name = name;
                this.x = x;
                this.y = y;
                this.defaultX = x;
                this.defaultY = y;
                this.type = type;
                this.code = code;
                this.scale = scale;
            }
        }

        PadView() {
            super(MainActivity.this);

            setLayerType(View.LAYER_TYPE_SOFTWARE, null);

            add("LB", .10f, .10f, BUTTON, 102, 1f);
            add("LT", .19f, .10f, TRIGGER, 0, 1f);

            add("UP", .25f, .36f, BUTTON, 19, .85f);
            add("DOWN", .25f, .52f, BUTTON, 20, .85f);
            add("LEFT", .19f, .44f, BUTTON, 21, .85f);
            add("RIGHT", .31f, .44f, BUTTON, 22, .85f);

            add("LS", .23f, .76f, STICK, 0, 1f);
            add("L3", .33f, .81f, BUTTON, 106, .75f);

            add("RT", .81f, .10f, TRIGGER, 1, 1f);
            add("RB", .90f, .10f, BUTTON, 103, 1f);

            add("Y", .84f, .37f, BUTTON, 100, .85f);
            add("X", .79f, .46f, BUTTON, 99, .85f);
            add("B", .90f, .46f, BUTTON, 97, .85f);
            add("A", .84f, .55f, BUTTON, 96, .85f);

            add("RS", .77f, .76f, STICK, 1, 1f);
            add("R3", .67f, .81f, BUTTON, 107, .75f);

            add("TV", .45f, .10f, ACTION, ACT_DISPLAY, .65f);
            add("E", .50f, .10f, ACTION, ACT_EDIT, .65f);
            add("D", .55f, .10f, ACTION, ACT_DISPLAY, .65f);
            add("T", .60f, .10f, ACTION, ACT_TOUCH, .65f);

            add("START", .68f, .10f, BUTTON, 108, .65f);
            add("BACK", .43f, .20f, BUTTON, 109, .65f);

            add("-", .50f, .20f, ACTION, ACT_MINUS, .65f);
            add("R", .55f, .20f, ACTION, ACT_RESET, .65f);
            add("+", .60f, .20f, ACTION, ACT_PLUS, .65f);

            loadLayout();
        }

        private void add(String name, float x, float y,
                         int type, int code, float scale) {
            controls.add(new Control(
                    name, x, y, type, code, scale));
        }

        private void loadLayout() {
            for (int i = 0; i < controls.size(); i++) {
                Control c = controls.get(i);

                c.x = prefs.getFloat("x" + i, c.defaultX);
                c.y = prefs.getFloat("y" + i, c.defaultY);
                c.scale = prefs.getFloat("s" + i, c.scale);
            }
        }

        private void saveLayout() {
            SharedPreferences.Editor editor = prefs.edit();

            for (int i = 0; i < controls.size(); i++) {
                Control c = controls.get(i);

                editor.putFloat("x" + i, c.x);
                editor.putFloat("y" + i, c.y);
                editor.putFloat("s" + i, c.scale);
            }

            editor.apply();
        }

        private void resetLayout() {
            for (Control c : controls) {
                c.x = c.defaultX;
                c.y = c.defaultY;
                c.scale = 1f;
            }

            selected = -1;
            saveLayout();
            invalidate();
        }

        private float clamp(float value) {
            return Math.max(-1f, Math.min(1f, value));
        }

        private float radius(Control c) {
            float base = Math.min(getWidth(), getHeight());

            if (c.type == STICK) {
                return base * .085f * c.scale;
            }

            if (c.type == ACTION) {
                return base * .023f * c.scale;
            }

            return base * .042f * c.scale;
        }

        private float centerX(Control c) {
            return c.x * getWidth();
        }

        private float centerY(Control c) {
            return c.y * getHeight();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);

            canvas.drawColor(Color.rgb(249, 250, 253));

            paint.setColor(Color.rgb(226, 230, 239));

            for (int x = 5; x < getWidth(); x += 19) {
                for (int y = 5; y < getHeight(); y += 19) {
                    canvas.drawCircle(x, y, 1.2f, paint);
                }
            }

            for (Control c : controls) {
                if (touchMode && c.name.equals("RS")) continue;

                if (!editing && (c.name.equals("-")
                        || c.name.equals("+")
                        || c.name.equals("R"))) continue;

                drawControl(canvas, c);
            }

            paint.setColor(Color.rgb(75, 80, 100));
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(11);
            paint.setFakeBoldText(true);

            String status = remote == null
                    ? "SHIZUKU DESCONECTADO"
                    : "SHIZUKU CONECTADO";

            canvas.drawText(status,
                    getWidth() / 2f,
                    getHeight() - 12,
                    paint);

            if (editing) {
                paint.setColor(Color.rgb(35, 100, 210));
                canvas.drawText(
                        "EDIÇÃO: ARRASTE OS CONTROLES • USE + E -",
                        getWidth() / 2f,
                        getHeight() - 30,
                        paint);
            }

            if (touchMode) {
                paint.setColor(Color.rgb(35, 100, 210));
                canvas.drawText(
                        "MODO TOUCH",
                        getWidth() / 2f,
                        getHeight() - 30,
                        paint);
            }
        }

        private void drawControl(Canvas canvas, Control c) {
            float cx = centerX(c);
            float cy = centerY(c);
            float r = radius(c);

            boolean stick = c.type == STICK;

            int color = Color.rgb(54, 49, 79);

            if (c.name.equals("A")) color = Color.rgb(40, 160, 80);
            if (c.name.equals("B")) color = Color.rgb(210, 65, 75);
            if (c.name.equals("X")) color = Color.rgb(45, 130, 205);
            if (c.name.equals("Y")) color = Color.rgb(225, 185, 45);

            if (editing && controls.indexOf(c) == selected) {
                color = Color.rgb(40, 120, 220);
            }

            paint.setColor(color);

            if (stick) {
                canvas.drawCircle(cx, cy, r, paint);

                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(3);
                paint.setColor(Color.rgb(30, 28, 45));
                canvas.drawCircle(cx, cy, r, paint);
                paint.setStyle(Paint.Style.FILL);

                float sx = c.name.equals("LS") ? leftX : rightX;
                float sy = c.name.equals("LS") ? leftY : rightY;

                paint.setColor(Color.rgb(105, 100, 135));
                canvas.drawCircle(
                        cx + sx * r * .60f,
                        cy + sy * r * .60f,
                        r * .34f,
                        paint);
            } else {
                RectF rect = new RectF(
                        cx - r, cy - r,
                        cx + r, cy + r);

                canvas.drawRoundRect(
                        rect, r * .35f, r * .35f, paint);
            }

            paint.setColor(Color.WHITE);
            paint.setTextAlign(Paint.Align.CENTER);
            paint.setTextSize(
                    c.type == ACTION ? r * .85f : r * .65f);
            paint.setFakeBoldText(true);

            String label = c.name;

            if (label.equals("UP")) label = "▲";
            if (label.equals("DOWN")) label = "▼";
            if (label.equals("LEFT")) label = "◀";
            if (label.equals("RIGHT")) label = "▶";

            canvas.drawText(label, cx,
                    cy + paint.getTextSize() * .34f, paint);
        }

        private int hitTest(float x, float y) {
            int best = -1;
            float bestDistance = Float.MAX_VALUE;

            for (int i = 0; i < controls.size(); i++) {
                Control c = controls.get(i);

                if (touchMode && c.name.equals("RS")) continue;

                if (!editing && (c.name.equals("-")
                        || c.name.equals("+")
                        || c.name.equals("R"))) continue;

                float dx = x - centerX(c);
                float dy = y - centerY(c);

                float distance = dx * dx + dy * dy;
                float limit = radius(c) * 1.35f;

                if (distance < limit * limit
                        && distance < bestDistance) {
                    best = i;
                    bestDistance = distance;
                }
            }

            return best;
        }

        private void performAction(Control c) {
            switch (c.code) {
                case ACT_EDIT:
                    editing = !editing;
                    Toast.makeText(MainActivity.this,
                            editing ? "Modo edição" : "Layout salvo",
                            Toast.LENGTH_SHORT).show();
                    saveLayout();
                    break;

                case ACT_DISPLAY:
                    detectDisplay();
                    break;

                case ACT_TOUCH:
                    touchMode = !touchMode;
                    rightX = rightY = 0;
                    sendStick(0, 0, 1);

                    Toast.makeText(MainActivity.this,
                            touchMode ? "Modo Touch ativado"
                                    : "Modo Touch desativado",
                            Toast.LENGTH_SHORT).show();
                    break;

                case ACT_MINUS:
                    resizeSelected(.85f);
                    break;

                case ACT_PLUS:
                    resizeSelected(1.15f);
                    break;

                case ACT_RESET:
                    resetLayout();
                    Toast.makeText(MainActivity.this,
                            "Layout restaurado",
                            Toast.LENGTH_SHORT).show();
                    break;
            }

            invalidate();
        }

        private void resizeSelected(float factor) {
            if (selected < 0) {
                Toast.makeText(MainActivity.this,
                        "Selecione um controle primeiro",
                        Toast.LENGTH_SHORT).show();
                return;
            }

            Control c = controls.get(selected);
            c.scale = Math.max(.45f,
                    Math.min(2.5f, c.scale * factor));

            saveLayout();
        }

        private void press(Control c, float x, float y) {
            if (c.type == BUTTON) {
                sendKey(c.code, true);
            } else if (c.type == TRIGGER) {
                sendTrigger(c.code, 1f);
            } else if (c.type == STICK) {
                updateStick(c, x, y);
            }
        }

        private void release(Control c) {
            if (c.type == BUTTON) {
                sendKey(c.code, false);
            } else if (c.type == TRIGGER) {
                sendTrigger(c.code, 0f);
            } else if (c.type == STICK) {
                if (c.code == 0) {
                    leftX = leftY = 0;
                    sendStick(0, 0, 0);
                } else {
                    rightX = rightY = 0;
                    sendStick(0, 0, 1);
                }
            }
        }

        private void updateStick(Control c, float x, float y) {
            float dx = (x - centerX(c)) / radius(c);
            float dy = (y - centerY(c)) / radius(c);

            float length = (float) Math.sqrt(dx * dx + dy * dy);

            if (length > 1f) {
                dx /= length;
                dy /= length;
            }

            dx = clamp(dx);
            dy = clamp(dy);

            if (c.code == 0) {
                leftX = dx;
                leftY = dy;
            } else {
                rightX = dx;
                rightY = dy;
            }

            sendStick(dx, dy, c.code);
        }

        private void releasePointer(int pointerId) {
            int index = pointers.indexOfKey(pointerId);

            if (index < 0) return;

            int target = pointers.valueAt(index);
            pointers.removeAt(index);

            if (target == CAMERA) {
                cameraPositions.remove(pointerId);
                rightX = rightY = 0;
                sendStick(0, 0, 1);
                return;
            }

            if (target < 0 || target >= controls.size()) return;

            Control c = controls.get(target);

            if (!editing) {
                release(c);
            } else {
                saveLayout();
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            int index = event.getActionIndex();
            int pointerId = event.getPointerId(index);

            float x = event.getX(index);
            float y = event.getY(index);

            if (action == MotionEvent.ACTION_DOWN
                    || action == MotionEvent.ACTION_POINTER_DOWN) {

                int target = hitTest(x, y);

                if (editing && target >= 0) {
                    Control c = controls.get(target);

                    if (c.code == ACT_MINUS
                            || c.code == ACT_PLUS
                            || c.code == ACT_RESET) {
                        performAction(c);
                        return true;
                    }

                    selected = target;
                    pointers.put(pointerId, target);
                    invalidate();
                    return true;
                }

                if (target < 0 && touchMode && !editing) {
                    pointers.put(pointerId, CAMERA);
                    cameraPositions.put(pointerId,
                            new float[]{x, y});
                    return true;
                }

                if (target >= 0) {
                    Control c = controls.get(target);

                    if (c.type == ACTION) {
                        performAction(c);
                    } else {
                        pointers.put(pointerId, target);
                        press(c, x, y);
                    }
                }

                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_MOVE) {
                for (int i = 0; i < event.getPointerCount(); i++) {
                    int id = event.getPointerId(i);
                    int target = pointers.get(id, -1);

                    float px = event.getX(i);
                    float py = event.getY(i);

                    if (target == CAMERA) {
                        float[] previous = cameraPositions.get(id);

                        if (previous != null) {
                            float dx = (px - previous[0])
                                    / Math.max(1, getWidth() * .08f);

                            float dy = (py - previous[1])
                                    / Math.max(1, getHeight() * .08f);

                            rightX = clamp(dx);
                            rightY = clamp(dy);

                            sendStick(rightX, rightY, 1);

                            previous[0] = px;
                            previous[1] = py;
                        }

                    } else if (target >= 0
                            && target < controls.size()) {

                        Control c = controls.get(target);

                        if (editing) {
                            c.x = Math.max(.03f,
                                    Math.min(.97f, px / getWidth()));

                            c.y = Math.max(.05f,
                                    Math.min(.95f, py / getHeight()));
                        } else if (c.type == STICK) {
                            updateStick(c, px, py);
                        }
                    }
                }

                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_UP
                    || action == MotionEvent.ACTION_POINTER_UP) {
                releasePointer(pointerId);
                invalidate();
                return true;
            }

            if (action == MotionEvent.ACTION_CANCEL) {
                for (int i = pointers.size() - 1; i >= 0; i--) {
                    releasePointer(pointers.keyAt(i));
                }

                invalidate();
                return true;
            }

            return true;
        }
    }
}
