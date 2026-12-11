package com.piranport.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/** 战巡的实体表面，路径和板件都以模型单位定义。 */
final class BattleCruiserPlating extends ModelPart.Cube {
    enum Surface {
        CARAPACE, EDGE, BELLY, METAL, DECK, VENT, LINER, JOINT,
        TAIL, PRONG, ROSE, PIPE, JACKET, LEGGING, BOOT, SEAM,
        SKIN, FACE, WHITE, SILVER, DARK, OPTIC, MUZZLE, COLLAR
    }
    record Knot(float x, float y, float z, float width, float thickness) {}
    private record Quad(Vector3f[] vertices, Vector3f normal, float[] uv) {}
    private final List<Quad> quads = new ArrayList<>();

    private BattleCruiserPlating() {
        super(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, false, 256, 256, Set.of());
    }

    static BattleCruiserPlating sweep(Surface material, int sides, Knot... knots) {
        return sleeve(material,sides,knots[0],knots[knots.length-1],knots);
    }

    static BattleCruiserPlating sleeve(Surface material, int sides, Knot beforeStart, Knot afterEnd, Knot... knots) {
        var mesh = new BattleCruiserPlating();
        var rings = new Vector3f[knots.length][sides];
        float[] dist = new float[knots.length];
        for (int i = 0; i < knots.length; i++) {
            Knot k = knots[i], before = i==0 ? beforeStart : knots[i-1];
            Knot after = i==knots.length-1 ? afterEnd : knots[i+1];
            float dx = after.x-before.x, dy = after.y-before.y, len = (float)Math.hypot(dx,dy);
            float dz = after.z-before.z;
            float t = Math.max(.0001F, (float)Math.sqrt(len*len+dz*dz));
            float nx = len < .0001F ? 1 : dy/len, ny = len < .0001F ? 0 : -dx/len;
            float bx = -ny*dz/t, by=nx*dz/t, bz = -len/t;
            if (i > 0) dist[i] = dist[i-1] + center(k).distance(center(before));
            for (int j = 0; j < sides; j++) {
                double a = 2*Math.PI*j/sides;
                float w = k.width*(float)Math.cos(a);
                float d = k.thickness*(float)Math.sin(a);
                rings[i][j] = new Vector3f(k.x+nx*w+bx*d, k.y+ny*w+by*d, k.z+bz*d);
            }
        }
        for (int i = 1; i < knots.length; i++) {
            var inside = center(knots[i-1]).lerp(center(knots[i]), .5F);
            for (int j = 0; j < sides; j++) {
                int n = (j+1)%sides;
                var vertices = new Vector3f[]{rings[i-1][j],rings[i-1][n],rings[i][n],rings[i][j]};
                float u0 = (float)j/sides, u1 = (float)(j+1)/sides;
                float v0 = dist[i-1]/dist[dist.length-1], v1 = dist[i]/dist[dist.length-1];
                var uv = rect(u0,v0,u1,v1);
                Surface surface = material;
                if (material == Surface.FACE) {
                    if (j < sides/2) {
                        for (int v = 0; v < 4; v++) {
                            uv[2*v] = clamp(.5F+vertices[v].x/4.30F);
                            uv[2*v+1] = clamp((vertices[v].y+2.1F)/4.26F);
                        }
                    } else surface = Surface.SKIN;
                }
                mesh.quad(surface, inside, vertices, uv);
            }
        }
        for (int end : new int[]{0,knots.length-1}) {
            var inside = center(knots[end == 0 ? 1 : end-1]);
            var mid = center(knots[end]);
            for (int j = 0; j < sides; j++)
                mesh.quad(material == Surface.FACE ? Surface.SKIN : material, inside,
                        new Vector3f[]{mid,rings[end][j],rings[end][(j+1)%sides],mid},rect(.3F,.25F,.6F,.55F));
        }
        return mesh;
    }

    /** 沿轮廓倒角并封闭两面。弓形板件的轮廓按围绕中心的顺序排列。 */
    static BattleCruiserPlating shield(Surface front, Surface edge, float z, float depth, float... xy) {
        int count = xy.length/2;
        var mesh = new BattleCruiserPlating();
        float minX=xy[0],maxX=xy[0],minY=xy[1],maxY=xy[1],cx=0,cy=0;
        for (int j=0;j<count;j++) {
            float x=xy[2*j], y=xy[2*j+1];
            minX=Math.min(minX,x); maxX=Math.max(maxX,x); minY=Math.min(minY,y); maxY=Math.max(maxY,y);
            cx+=x/count; cy+=y/count;
        }
        var inside=new Vector3f(cx,cy,z);
        float[] scales={.83F,.96F,1,.92F,.74F}, levels={-1,-.78F,-.18F,.65F,1};
        var rings=new Vector3f[scales.length][count];
        for(int i=0;i<scales.length;i++) for(int j=0;j<count;j++)
            rings[i][j]=new Vector3f(cx+(xy[2*j]-cx)*scales[i],cy+(xy[2*j+1]-cy)*scales[i],z+levels[i]*depth);
        for(int i=0;i<rings.length-1;i++) for(int j=0;j<count;j++) {
            int n=(j+1)%count;
            var p=new Vector3f[]{rings[i][j],rings[i][n],rings[i+1][n],rings[i+1][j]};
            mesh.quad(i==0?front:edge,inside,p,i==0?project(p,minX,minY,maxX,maxY):rect(.04F,i*.20F,.9F,(i+1)*.20F));
        }
        for(int end:new int[]{0,rings.length-1}) {
            var mid=new Vector3f(cx,cy,z+levels[end]*depth);
            for(int j=0;j<count;j++) {
                var p=new Vector3f[]{mid,rings[end][j],rings[end][(j+1)%count],mid};
                mesh.quad(end==0?front:edge,inside,p,project(p,minX,minY,maxX,maxY));
            }
        }
        return mesh;
    }

    private static Vector3f center(Knot k) { return new Vector3f(k.x,k.y,k.z); }
    private static float clamp(float x) { return Math.max(0,Math.min(1,x)); }
    private static float[] project(Vector3f[] p,float x,float y,float right,float bottom) {
        float[] uv=new float[8];
        for(int i=0;i<4;i++) { uv[2*i]=(p[i].x-x)/(right-x); uv[2*i+1]=(p[i].y-y)/(bottom-y); }
        return uv;
    }
    private static float[] rect(float l,float t,float r,float b) { return new float[]{l,t,r,t,r,b,l,b}; }

    private void quad(Surface s,Vector3f inside,Vector3f[] p,float[] uv) {
        var n=p[1].sub(p[0],new Vector3f()).cross(p[2].sub(p[0],new Vector3f()));
        if(n.lengthSquared()<1e-12F) return;
        n.normalize();
        if(n.dot(p[1].sub(inside,new Vector3f()))<0) {
            n.negate(); var tmp=p[1]; p[1]=p[3]; p[3]=tmp;
            for(int j=0;j<2;j++){float t=uv[2+j];uv[2+j]=uv[6+j];uv[6+j]=t;}
        }
        for(int i=0;i<4;i++) {
            uv[2*i]=(s.ordinal()%8*32+.5F+clamp(uv[2*i])*31)/256F;
            uv[2*i+1]=(s.ordinal()/8*32+.5F+clamp(uv[2*i+1])*31)/256F;
        }
        quads.add(new Quad(p,n,uv));
    }

    @Override
    public void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
        var pos=new Vector3f();
        var normal=new Vector3f();
        for(var quad:quads) {
            pose.transformNormal(quad.normal,normal);
            for(int i=0;i<4;i++) {
                var v=quad.vertices[i];
                pose.pose().transformPosition(v.x/16F,v.y/16F,v.z/16F,pos);
                buffer.addVertex(pos.x,pos.y,pos.z,color,quad.uv[2*i],quad.uv[2*i+1],overlay,light,normal.x,normal.y,normal.z);
            }
        }
    }
}
