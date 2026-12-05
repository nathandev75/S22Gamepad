package br.com.s22gamepad;

import android.app.Activity;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Parcel;
import android.content.ComponentName;
import android.content.ServiceConnection;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Color;
import android.graphics.RectF;
import android.view.View;
import android.view.MotionEvent;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Button;
import android.widget.Toast;
import android.content.SharedPreferences;
import android.view.WindowManager;
import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    private static final int REQ = 44;
    private static final String DESC = "br.com.s22gamepad.RemoteInputService";
    private static final int DISPLAY = 9;
    private IBinder remote;
    private boolean editing = false;
    private PadView pad;
    private final Shizuku.UserServiceArgs args =
            new Shizuku.UserServiceArgs(new ComponentName("br.com.s22gamepad",
                    "br.com.s22gamepad.RemoteInputService"))
                    .daemon(false).processNameSuffix("gamepad").tag("s22-gamepad").version(1);

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder service) {
            remote = service;
            runOnUiThread(() -> Toast.makeText(MainActivity.this, "Shizuku conectado • TV: Display 9", Toast.LENGTH_SHORT).show());
        }
        @Override public void onServiceDisconnected(ComponentName name) { remote = null; }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(17, 20, 27));
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText("  S22 GAMEPAD");
        title.setTextColor(Color.WHITE); title.setTextSize(16);
        top.addView(title, new LinearLayout.LayoutParams(0, 48, 1));
        Button connect = new Button(this); connect.setText("Conectar");
        connect.setOnClickListener(v -> connectShizuku());
        top.addView(connect);
        Button edit = new Button(this); edit.setText("Editar layout");
        edit.setOnClickListener(v -> {
            editing = !editing;
            edit.setText(editing ? "Concluir" : "Editar layout");
            pad.setEditing(editing);
        });
        top.addView(edit);
        Button opacity = new Button(this); opacity.setText("Transparência");
        opacity.setOnClickListener(v -> pad.changeAlpha());
        top.addView(opacity);
        Button hide = new Button(this); hide.setText("Ocultar");
        hide.setOnClickListener(v -> pad.toggleVisible());
        top.addView(hide);
        Button reset = new Button(this); reset.setText("Padrão");
        reset.setOnClickListener(v -> pad.resetLayout());
        top.addView(reset);
        root.addView(top, new LinearLayout.LayoutParams(-1, 48));
        pad = new PadView();
        root.addView(pad, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        Shizuku.addRequestPermissionResultListener((requestCode, grantResult) -> {
            if (requestCode == REQ && grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                connectShizuku();
            } else if (requestCode == REQ) {
                Toast.makeText(this, "Permissão do Shizuku negada", Toast.LENGTH_SHORT).show();
            }
        });
        if (Shizuku.pingBinder() && Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            connectShizuku();
        }
    }

    private void connectShizuku() {
        if (!Shizuku.pingBinder()) {
            Toast.makeText(this, "Inicie o Shizuku primeiro", Toast.LENGTH_LONG).show();
            return;
        }
        if (Shizuku.checkSelfPermission() != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            Shizuku.requestPermission(REQ);
            return;
        }
        Shizuku.bindUserService(args, connection);
    }

    @Override protected void onActivityResult(int r, int c, android.content.Intent d) {
        super.onActivityResult(r,c,d);
    }
    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ && grantResults.length > 0 && grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED)
            connectShizuku();
    }

    private void sendKey(int code, boolean down) {
        if (remote == null) return;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(DESC); d.writeInt(code); d.writeInt(down ? 1 : 0);
            remote.transact(1, d, r, 0); r.readException();
        } catch (Exception ignored) { } finally { d.recycle(); r.recycle(); }
    }
    private void sendStick(float x, float y, int stick) {
        if (remote == null) return;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(DESC); d.writeFloat(x); d.writeFloat(y); d.writeInt(stick);
            remote.transact(2, d, r, 0); r.readException();
        } catch (Exception ignored) { } finally { d.recycle(); r.recycle(); }
    }
    private void sendTrigger(int axis, float value) {
        if (remote == null) return;
        Parcel d = Parcel.obtain(), r = Parcel.obtain();
        try {
            d.writeInterfaceToken(DESC); d.writeInt(axis); d.writeFloat(value);
            remote.transact(3, d, r, 0); r.readException();
        } catch (Exception ignored) { } finally { d.recycle(); r.recycle(); }
    }

    private class PadView extends View {
        private final Paint p = new Paint(3);
        private final SharedPreferences prefs = getSharedPreferences("layout", MODE_PRIVATE);
        private final String[] names = {"A","B","X","Y","LB","RB","LT","RT","START","BACK","L3","R3","↑","↓","←","→","LS","RS"};
        private final int[] codes = {96,97,99,100,102,103,104,105,108,109,106,107,19,20,21,22,0,0};
        private float[] x = new float[names.length], y = new float[names.length], scale = new float[names.length], alpha = new float[names.length];
        private boolean[] visible = new boolean[names.length];
        private int active = -1, activePointer = -1, selected = -1;
        private float lastX, lastY, stickX, stickY, rightX, rightY;
        private int activeStick = 0;
        private boolean isEditing = false;
        private final float radius = 30;

        PadView() {
            super(MainActivity.this);
            setLayerType(View.LAYER_TYPE_SOFTWARE, null);
            float[] dx = {.88f,.96f,.80f,.88f,.16f,.84f,.28f,.72f,.50f,.42f,.16f,.84f,.10f,.10f,.05f,.15f,.23f,.77f};
            float[] dy = {.55f,.43f,.43f,.31f,.12f,.12f,.25f,.25f,.10f,.10f,.80f,.80f,.47f,.65f,.56f,.56f,.68f,.68f};
            for (int i=0;i<names.length;i++) {
                x[i]=prefs.getFloat("x"+i,dx[i]); y[i]=prefs.getFloat("y"+i,dy[i]);
                scale[i]=prefs.getFloat("s"+i,1f); alpha[i]=prefs.getFloat("a"+i,.88f);
                visible[i]=prefs.getBoolean("v"+i,true);
            }
        }
        void setEditing(boolean b) { isEditing=b; invalidate(); }
        void resetLayout() {
            prefs.edit().clear().apply();
            float[] dx = {.88f,.96f,.80f,.88f,.16f,.84f,.28f,.72f,.50f,.42f,.16f,.84f,.10f,.10f,.05f,.15f,.23f,.77f};
            float[] dy = {.55f,.43f,.43f,.31f,.12f,.12f,.25f,.25f,.10f,.10f,.80f,.80f,.47f,.65f,.56f,.56f,.68f,.68f};
            for(int i=0;i<names.length;i++){x[i]=dx[i];y[i]=dy[i];scale[i]=1f;alpha[i]=.88f;visible[i]=true;}
            selected=-1; save(); invalidate();
        }
        void changeAlpha() {
            if (selected < 0) { Toast.makeText(MainActivity.this, "Selecione um controle no modo de edição", Toast.LENGTH_SHORT).show(); return; }
            float a=alpha[selected];
            alpha[selected] = a > .8f ? .58f : (a > .45f ? .28f : .9f);
            save(); invalidate();
        }
        void toggleVisible() {
            if (selected < 0) { Toast.makeText(MainActivity.this, "Selecione um controle no modo de edição", Toast.LENGTH_SHORT).show(); return; }
            visible[selected] = !visible[selected];
            save(); invalidate();
        }
        private float px(int i){return x[i]*getWidth();}
        private float py(int i){return y[i]*getHeight();}
        @Override protected void onDraw(Canvas c) {
            super.onDraw(c);
            p.setTextAlign(Paint.Align.CENTER); p.setTextSize(15); p.setFakeBoldText(true);
            for(int i=0;i<names.length;i++){
                if (!visible[i]) continue;
                float rr=radius*scale[i];
                p.setColor(isEditing ? Color.argb(100,80,150,255) : Color.argb((int)(alpha[i]*210),48,57,72));
                c.drawCircle(px(i),py(i),rr,p);
                p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(2); p.setColor(Color.argb(220,220,230,245));
                c.drawCircle(px(i),py(i),rr,p); p.setStyle(Paint.Style.FILL);
                p.setColor(Color.WHITE); c.drawText(names[i],px(i),py(i)+5,p);
            }
            drawStick(c,16,Color.rgb(90,170,255)); drawStick(c,17,Color.rgb(255,170,90));
            if(isEditing){p.setColor(Color.WHITE);p.setTextSize(12);c.drawText("ARRASTE PARA MOVER • TOQUE EM UM CONTROLE PARA AUMENTAR",getWidth()/2f,getHeight()-12,p);}
        }
        private void drawStick(Canvas c,int i,int color){
            float r=47*scale[i], cx=px(i), cy=py(i);
            p.setColor(0x553b4658); c.drawCircle(cx,cy,r,p);
            p.setStyle(Paint.Style.STROKE);p.setColor(color);p.setStrokeWidth(3);c.drawCircle(cx,cy,r,p);p.setStyle(Paint.Style.FILL);
            float sx=(i==16?stickX:rightX), sy=(i==16?stickY:rightY);
            p.setColor(color);c.drawCircle(cx+sx*r*.65f,cy+sy*r*.65f,r*.30f,p);
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            int action=e.getActionMasked(), idx=e.getActionIndex(), id=e.getPointerId(idx);
            float tx=e.getX(idx), ty=e.getY(idx);
            if(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_POINTER_DOWN){
                if(isEditing){
                    active=nearest(tx,ty); activePointer=id;
                    if(active>=0){selected=active;lastX=tx;lastY=ty;}
                } else {
                    int hit=nearest(tx,ty);
                    if(hit>=0){
                        active=hit;activePointer=id;
                        if(hit==16||hit==17){activeStick=hit==16?0:1; updateStick(tx,ty,activeStick);}
                        else if(codes[hit]!=0) sendKey(codes[hit],true);
                        else if(hit>=12&&hit<=15) sendKey(codes[hit-12],true);
                    }
                }
                invalidate();return true;
            }
            if(action==MotionEvent.ACTION_MOVE){
                for(int k=0;k<e.getPointerCount();k++){
                    if(e.getPointerId(k)!=activePointer) continue;
                    tx=e.getX(k);ty=e.getY(k);
                    if(isEditing&&active>=0){x[active]=Math.max(.03f,Math.min(.97f,tx/getWidth()));y[active]=Math.max(.08f,Math.min(.92f,ty/getHeight()));}
                    else if(active==16||active==17) updateStick(tx,ty,active==16?0:1);
                }
                invalidate();return true;
            }
            if(action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_POINTER_UP || action==MotionEvent.ACTION_CANCEL){
                if(active>=0){
                    if(isEditing){scale[active]=Math.min(1.8f,scale[active]+.08f);save();}
                    else if(active==16||active==17){if(active==16){stickX=stickY=0;sendStick(0,0,0);}else{rightX=rightY=0;sendStick(0,0,1);}}
                    else if(codes[active]!=0)sendKey(codes[active],false);
                    else if(active>=12&&active<=15)sendKey(codes[active-12],false);
                }
                active=-1;activePointer=-1;invalidate();return true;
            }
            return true;
        }
        private int nearest(float tx,float ty){
            int best=-1;float bd=Float.MAX_VALUE;
            for(int i=0;i<names.length;i++){if(!visible[i]) continue;float dx=tx-px(i),dy=ty-py(i);float d=dx*dx+dy*dy;float lim=(i>=16?65:55)*scale[i];if(d<lim*lim&&d<bd){best=i;bd=d;}}
            return best;
        }
        private void updateStick(float tx,float ty,int which){
            int i=which==0?16:17;float dx=(tx-px(i))/(55*scale[i]),dy=(ty-py(i))/(55*scale[i]);
            float len=(float)Math.sqrt(dx*dx+dy*dy);if(len>1){dx/=len;dy/=len;}
            if(which==0){stickX=dx;stickY=dy;}else{rightX=dx;rightY=dy;}
            sendStick(dx,dy,which);
        }
        private void save(){
            SharedPreferences.Editor ed=prefs.edit();
            for(int i=0;i<names.length;i++){ed.putFloat("x"+i,x[i]);ed.putFloat("y"+i,y[i]);ed.putFloat("s"+i,scale[i]);ed.putFloat("a"+i,alpha[i]);ed.putBoolean("v"+i,visible[i]);}
            ed.apply();
        }
    }
}
