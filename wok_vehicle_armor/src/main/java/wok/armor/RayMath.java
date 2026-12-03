package wok.armor;

/** Geometry and penetration without Minecraft dependencies, also used by the test harness. */
public final class RayMath {
    public record Entry(double t, double exit, int axis, double sign) {}
    public static Entry intersect(double[] origin, double[] dir, double[] half, double limit) {
        double near = -Double.MAX_VALUE, far = Double.MAX_VALUE;
        int axis = -1; double sign = 0;
        for (int i=0;i<3;i++) {
            if (Math.abs(dir[i]) < 1e-10) {
                if (origin[i] < -half[i] || origin[i] > half[i]) return null;
                continue;
            }
            double a = (-half[i]-origin[i])/dir[i], b = (half[i]-origin[i])/dir[i];
            double s = -1;
            if (a > b) { double tmp=a; a=b; b=tmp; s=1; }
            if (a > near) { near=a; axis=i; sign=s; }
            far = Math.min(far,b);
            if (far < near) return null;
        }
        if (axis < 0 || far < 0 || near > limit) return null;
        return new Entry(Math.max(0,near),far,axis,sign);
    }
    public static double effective(double thickness, double cosine, boolean angle, double cap) {
        if (thickness == 0) return 0;
        return thickness * (angle ? Math.min(cap,1/Math.max(1e-6,Math.abs(cosine))) : 1);
    }
    public static boolean penetrates(double penetration, double effective) {
        return penetration > 0 && penetration + 1e-8 >= effective;
    }
    private RayMath() {}
}
