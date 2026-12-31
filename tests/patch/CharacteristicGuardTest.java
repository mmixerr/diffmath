package org.diffmath.solver.patch;
import java.util.Arrays;
import java.util.List;

public final class CharacteristicGuardTest {
    static int checks=0;
    static void ck(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    static CharacteristicGuard.Root rr(double x,int m){return new CharacteristicGuard.Root(x,0,m);}
    static CharacteristicGuard.Root z(double x,double y,int m){return new CharacteristicGuard.Root(x,y,m);}
    static CharacteristicGuard.Certificate good(double[] a,double forcing,CharacteristicGuard.Root... roots){
        CharacteristicGuard.Certificate c=CharacteristicGuard.verify(a,forcing,Arrays.asList(roots));
        ck(c.accepted,"Expected valid; "+c.error);
        ck(c.latex!=null&&c.latex.startsWith("y(x)\\approx "), "Approximate LaTex must be explicit");
        ck(c.order==a.length-1,"ODE order");
        ck(c.maxRootResidual<=2e-8&&c.maxCoefficientResidual<=5e-8,"Certificate residual");
        for(int i=1;i<=c.order;i++)ck(c.latex.contains("C_{"+i+"}"),"Basis constant C"+i);
        return c;
    }
    static void bad(double[] a,double forcing,CharacteristicGuard.Root... roots){
        CharacteristicGuard.Certificate c=CharacteristicGuard.verify(a,forcing,Arrays.asList(roots));ck(!c.accepted&&c.latex==null,"Bad roots must not yield formula");
    }
    static void testInitial(CharacteristicGuard.Certificate c,double x,double[] values,double[] constants,boolean valid){
        CharacteristicGuard.InitialCheck r=CharacteristicGuard.verifyInitial(c,x,values,constants);
        ck(r.accepted==valid,"Initial expected "+valid+", got "+r.message+" residual "+r.maxResidual);
    }
    static double[] mul(double[] a,double[] b){double[] c=new double[a.length+b.length-1];for(int i=0;i<a.length;i++)for(int j=0;j<b.length;j++)c[i+j]+=a[i]*b[j];return c;}
    static void standard(){
        // y''-3y'+2y=0 -> e^x + e^(2x)
        CharacteristicGuard.Certificate c=good(new double[]{2,-3,1},0,rr(1,1),rr(2,1));
        testInitial(c,0,new double[]{3,5},new double[]{1,2},true);
        testInitial(c,0,new double[]{3,4},new double[]{1,2},false);
        double x=.7;testInitial(c,x,new double[]{Math.exp(x)+2*Math.exp(2*x),Math.exp(x)+4*Math.exp(2*x)},new double[]{1,2},true);
        // Oscillator with constant forcing 2; particular 2.
        c=good(new double[]{1,0,1},2,z(0,1,1),z(0,-1,1));
        ck(c.particularPower==0&&c.particularCoefficient==2,"constant forced particular");
        ck(c.latex.contains("\\sin")&&c.latex.contains("\\cos"),"conjugate real basis");
        testInitial(c,Math.PI/2,new double[]{5,-2},new double[]{2,3},true);
        testInitial(c,0,new double[]{4,3},new double[]{2,3},true);
        // (D-1)^6, includes repeated exponential times powers.
        c=good(new double[]{1,-6,15,-20,15,-6,1},0,rr(1,6));
        ck(c.latex.contains("x^{5}"),"sixfold root basis");
        // Basis constants C1=1, C2=2, all others 0 -> (1+2x)e^x.
        double[] iv=new double[6]; for(int j=0;j<6;j++)iv[j]=1+2*j;
        testInitial(c,0,iv,new double[]{1,2,0,0,0,0},true);
        iv[5]+=1;testInitial(c,0,iv,new double[]{1,2,0,0,0,0},false);
        // y^(8)=40320 -> y_p=x^8, homogeneous polynomial powers 0..7.
        c=good(new double[]{0,0,0,0,0,0,0,0,1},40320,rr(0,8));
        ck(c.particularPower==8&&c.particularCoefficient==1&&c.latex.contains("+1\\,x^{8}"),"pure derivative particular");
        double[] zero=new double[8];testInitial(c,0,zero,zero,true);
        // (D^2+1)^2 complex repeated pair; sample y=x sin x.
        c=good(new double[]{1,0,2,0,1},0,z(0,1,2),z(0,-1,2));
        testInitial(c,0,new double[]{0,0,2,0},new double[]{0,0,0,1},true);
        // y^(4)+y=0
        double q=Math.sqrt(.5);
        c=good(new double[]{1,0,0,0,1},0,z(q,q,1),z(q,-q,1),z(-q,q,1),z(-q,-q,1));
        testInitial(c,0,new double[]{0,0,0,0},new double[]{0,0,0,0},true);
        // y''+2y'=4 -> 2x particular.
        c=good(new double[]{0,2,1},4,rr(0,1),rr(-2,1));
        ck(c.particularPower==1&&c.particularCoefficient==2,"first zero derivative coefficient");
        testInitial(c,0,new double[]{3,0},new double[]{2,1},true);
        // y'''=6 -> x^3 particular.
        c=good(new double[]{0,0,0,1},6,rr(0,3));
        ck(c.particularPower==3&&c.particularCoefficient==1,"third order particular");
        testInitial(c,1,new double[]{1,3,6},new double[]{0,0,0},true);
    }
    static void invalid(){
        bad(new double[]{2,-3,1},0,rr(1,2));
        bad(new double[]{2,-3,1},0,rr(1,1),rr(1,1));
        bad(new double[]{2,-3,1},0,rr(1,1),rr(3,1));
        bad(new double[]{1,0,1},0,z(0,1,2));
        bad(new double[]{1,0,1},0,z(0,1,1),z(0,1.1,1));
        bad(new double[]{1,0,1},0,z(0,1,1));
        bad(new double[]{1,0,1},0,z(Double.NaN,1,1),z(0,-1,1));
        bad(new double[]{1,0,0},0,rr(0,2));
        bad(new double[]{0,0,1},Double.NaN,rr(0,2));
        bad(new double[]{1,-2,1},0,rr(1,1),rr(1+1e-8,1));
        bad(new double[]{0,0,1},0,z(0,1e-10,1),z(0,-1e-10,1));
        bad(new double[]{1,1},0,rr(-1,1));
    }
    static void generated(){
        // Independently construct characteristic polynomials from real linear factors and
        // real quadratic factors for complex roots. Mix orders and multiplicities 2..8.
        java.util.Random random=new java.util.Random(9714);
        for(int n=2;n<=8;n++)for(int i=0;i<20;i++){
            int remain=n,realIndex=0,complexIndex=0;
            java.util.List<CharacteristicGuard.Root> roots=new java.util.ArrayList<>();
            double[] poly={1};
            while(remain>0){
                if(remain>=2&&random.nextBoolean()){
                    double re=-2+complexIndex,im=1+complexIndex;
                    int m=1;if(remain>=4&&random.nextBoolean())m=2;
                    roots.add(z(re,im,m));roots.add(z(re,-im,m));complexIndex++;
                    for(int j=0;j<m;j++)poly=mul(poly,new double[]{re*re+im*im,-2*re,1});
                    remain-=2*m;
                }else{
                    double r=-4+realIndex*2;
                    int m=remain>=2&&random.nextBoolean()?2:1;
                    roots.add(rr(r,m));realIndex++;
                    for(int j=0;j<m;j++)poly=mul(poly,new double[]{-r,1});
                    remain-=m;
                }
            }
            CharacteristicGuard.Certificate c=good(poly,0,roots.toArray(new CharacteristicGuard.Root[0]));
            testInitial(c,0,new double[n],new double[n],true);
            CharacteristicGuard.Root changed=roots.get(0);
            roots.set(0,new CharacteristicGuard.Root(changed.re+.12,changed.im,changed.multiplicity));
            bad(poly,0,roots.toArray(new CharacteristicGuard.Root[0]));
        }
    }
    public static void main(String[] args){standard();invalid();generated();System.out.println("CHARACTERISTIC GUARD: "+checks+" checks passed");}
}

