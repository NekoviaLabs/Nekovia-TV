package ru.familynet.tv;
import android.content.Context;
import android.graphics.*;
import android.view.View;

final class Icons extends View {
    private static final java.util.Map<Integer,Bitmap> DOCK=new java.util.HashMap<>();
    private Bitmap dockIcon(){
        int id;switch(kind){
            case "anixart":id=R.drawable.fn_dock_anixart;break;
            case "byebyedpi":id=R.drawable.fn_dock_byebyedpi;break;
            case "tivimate":id=R.drawable.fn_dock_tivimate;break;
            case "seena":id=R.drawable.fn_dock_seena;break;
            case "lift":id=R.drawable.fn_dock_lift;break;
            case "anime":id=R.drawable.fn_dock_anime;break;
            default:return null;
        }
        Bitmap b=DOCK.get(id);if(b==null){b=BitmapFactory.decodeResource(getResources(),id);if(b!=null)DOCK.put(id,b);}return b;
    }
    private String kind;private Bitmap original;private final Paint p=new Paint(3);
    private final Path path=new Path();
    private final RectF bitmapBounds=new RectF(3,3,45,45), originalBounds=new RectF(0,0,48,48);
    void setOriginal(Bitmap value){if(original!=value){original=value;invalidate();}}
    Icons(Context c,String kind){super(c);this.kind=kind;setLayerType(View.LAYER_TYPE_NONE,null);}
    void setKind(String next){if(!kind.equals(next)){kind=next;invalidate();}}
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);float size=Math.min(getWidth(),getHeight());c.save();c.translate((getWidth()-size)/2,(getHeight()-size)/2);c.scale(size/48,size/48);p.setColor(0xfff0f3f7);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(3.0f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
        Bitmap custom=original!=null?original:dockIcon();
        if(custom!=null){p.setStyle(Paint.Style.FILL);p.setColor(0xfff0f3f7);p.setFilterBitmap(true);
            c.drawBitmap(custom,null,original!=null?originalBounds:bitmapBounds,p);c.restore();return;}
        Path a=path;a.rewind();
        if(kind.startsWith("wifi")){
            int levels=kind.length()>4&&Character.isDigit(kind.charAt(4))?Character.digit(kind.charAt(4),10):0;
            for(int i=1;i<=3;i++){
                p.setColor(i+1<=levels?0xfff0f3f7:0xff707689);int radius=6+i*6;c.drawArc(24-radius,35-radius,24+radius,35+radius,226,88,false,p);
            }
            p.setStyle(Paint.Style.FILL);p.setColor(levels>0?0xfff0f3f7:0xff707689);c.drawCircle(24,34,2.7f,p);
            if(levels==0){p.setColor(0xfff0f3f7);p.setStyle(Paint.Style.STROKE);c.drawLine(8,10,38,40,p);}
            if(kind.endsWith("!")){p.setColor(0xfff1bc6c);p.setStyle(Paint.Style.STROKE);c.drawLine(42,27,42,34,p);c.drawPoint(42,40,p);}
            c.restore();return;
        }
        switch(kind){
            case "move":c.drawLine(5,24,43,24,p);c.drawLine(5,24,13,16,p);c.drawLine(5,24,13,32,p);c.drawLine(43,24,35,16,p);c.drawLine(43,24,35,32,p);break;
            case "info":c.drawCircle(24,24,17,p);c.drawLine(24,22,24,32,p);c.drawPoint(24,15,p);break;
            case "source":c.drawRoundRect(19,8,43,40,4,4,p);c.drawLine(4,24,29,24,p);c.drawLine(21,16,29,24,p);c.drawLine(29,24,21,32,p);break;
            case "ethernet":c.drawRoundRect(7,11,41,38,4,4,p);c.drawLine(14,32,34,32,p);for(int i=0;i<4;i++)c.drawLine(15+i*6,12,15+i*6,22,p);break;
            case "yt":c.drawRoundRect(3,10,45,38,8,8,p);a.moveTo(20,17);a.lineTo(32,24);a.lineTo(20,31);a.close();p.setStyle(Paint.Style.FILL);c.drawPath(a,p);break;
            case "kp":c.drawLine(15,9,15,39,p);for(int i=0;i<3;i++){c.save();c.rotate((i-1)*36,23,24);c.drawLine(23,24,39,24,p);c.restore();}break;
            case "wink":a.moveTo(7,16);a.lineTo(16,35);a.lineTo(24,23);a.lineTo(32,35);a.lineTo(41,16);c.drawPath(a,p);c.drawPoint(33,12,p);break;
            case "okko":c.drawCircle(16,24,10,p);c.drawOval(22,14,44,34,p);break;
            case "ivi":c.drawLine(8,17,8,33,p);a.moveTo(16,17);a.lineTo(24,33);a.lineTo(32,17);c.drawPath(a,p);c.drawLine(40,17,40,33,p);break;
            case "vk":c.drawRoundRect(4,11,44,37,8,8,p);a.moveTo(18,17);a.lineTo(31,24);a.lineTo(18,31);a.close();c.drawPath(a,p);break;
            case "music":c.drawOval(7,30,21,40,p);c.drawLine(21,34,21,8,p);c.drawLine(21,8,39,13,p);c.drawLine(21,17,39,22,p);break;
            case "web":c.drawCircle(24,24,18,p);c.drawOval(15,6,33,42,p);c.drawLine(6,24,42,24,p);break;
            case "play": c.drawRoundRect(5,10,43,38,7,7,p);a.moveTo(20,18);a.lineTo(30,24);a.lineTo(20,30);a.close();p.setStyle(Paint.Style.FILL);c.drawPath(a,p);break;
            case "movie": c.drawRoundRect(6,17,42,40,4,4,p);c.drawLine(6,26,42,26,p);c.drawLine(6,17,40,8,p);c.drawLine(9,12,15,16,p);c.drawLine(20,9,26,13,p);c.drawLine(31,6,37,10,p);break;
            case "tv": c.drawRoundRect(5,8,43,34,4,4,p);c.drawLine(24,34,24,40,p);c.drawLine(15,40,33,40,p);break;
            case "photo": for(int i=0;i<5;i++){c.save();c.rotate(i*72,24,24);c.drawOval(19,5,29,25,p);c.restore();}break;
            case "home": a.moveTo(5,23);a.lineTo(24,6);a.lineTo(43,23);a.moveTo(10,20);a.lineTo(10,41);a.lineTo(20,41);a.lineTo(20,30);a.lineTo(28,30);a.lineTo(28,41);a.lineTo(38,41);a.lineTo(38,20);c.drawPath(a,p);break;
            case "apps": p.setStyle(Paint.Style.FILL);for(int y=0;y<3;y++)for(int x=0;x<3;x++)c.drawCircle(11+x*13,11+y*13,3.8f,p);break;
            case "light": c.drawArc(11,5,37,31,130,280,false,p);c.drawLine(17,29,17,35,p);c.drawLine(31,29,31,35,p);c.drawLine(18,35,30,35,p);c.drawLine(20,41,28,41,p);break;
            case "temp": c.drawRoundRect(20,4,28,32,4,4,p);c.drawCircle(24,34,9,p);c.drawLine(24,15,24,34,p);break;
            case "door": c.drawRoundRect(9,5,39,43,4,4,p);c.drawCircle(24,17,6,p);c.drawCircle(24,33,4,p);break;
            case "moon": a.moveTo(34,7);a.cubicTo(12,2,1,25,15,39);a.cubicTo(29,49,44,31,42,23);a.cubicTo(32,34,18,18,34,7);c.drawPath(a,p);break;
            case "settings": c.drawCircle(24,24,13,p);c.drawCircle(24,24,5,p);for(int i=0;i<8;i++){c.save();c.rotate(i*45,24,24);c.drawLine(24,4,24,11,p);c.restore();}break;
            case "sofa": c.drawRoundRect(8,19,40,36,5,5,p);c.drawRoundRect(12,8,36,24,4,4,p);c.drawLine(12,37,12,42,p);c.drawLine(36,37,36,42,p);break;
            case "bed": c.drawRoundRect(5,17,43,36,4,4,p);c.drawRoundRect(8,8,40,19,4,4,p);c.drawLine(24,9,24,17,p);c.drawLine(8,36,8,42,p);c.drawLine(40,36,40,42,p);break;
            case "kitchen": c.drawRoundRect(7,11,41,42,3,3,p);c.drawLine(7,22,41,22,p);c.drawCircle(15,17,2,p);c.drawCircle(24,17,2,p);c.drawCircle(33,17,2,p);c.drawRoundRect(13,27,35,36,2,2,p);break;
            case "star": for(int i=0;i<10;i++){double ang=-Math.PI/2+i*Math.PI/5;float r=i%2==0?20:9;float x=24+(float)Math.cos(ang)*r,y=24+(float)Math.sin(ang)*r;if(i==0)a.moveTo(x,y);else a.lineTo(x,y);}a.close();c.drawPath(a,p);break;
            case "bath": c.drawArc(7,5,29,27,180,180,false,p);c.drawLine(7,16,7,42,p);c.drawLine(29,16,35,20,p);c.drawLine(25,27,22,32,p);c.drawLine(33,30,30,35,p);c.drawLine(39,26,36,31,p);break;
            case "back": c.drawLine(29,8,13,24,p);c.drawLine(13,24,29,40,p);break;
            case "cloud": a.moveTo(12,35);a.cubicTo(0,35,2,18,14,18);a.cubicTo(14,3,34,4,36,19);a.cubicTo(48,20,47,35,35,35);a.close();c.drawPath(a,p);break;
            case "snow": for(int i=0;i<3;i++){c.save();c.rotate(i*60,24,24);c.drawLine(24,5,24,43,p);c.drawLine(24,11,18,7,p);c.drawLine(24,11,30,7,p);c.drawLine(24,37,18,41,p);c.drawLine(24,37,30,41,p);c.restore();}break;
            case "sun": c.drawCircle(24,24,10,p);for(int i=0;i<8;i++){c.save();c.rotate(i*45,24,24);c.drawLine(24,4,24,8,p);c.restore();}break;
            case "rain": c.drawRoundRect(7,9,41,25,8,8,p);c.drawLine(16,30,13,39,p);c.drawLine(25,30,22,39,p);c.drawLine(34,30,31,39,p);break;
            default:c.drawRoundRect(8,8,40,40,8,8,p);c.drawLine(17,24,31,24,p);
        }c.restore();
    }
}
