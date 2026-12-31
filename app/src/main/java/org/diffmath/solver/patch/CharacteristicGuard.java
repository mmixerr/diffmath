package org.diffmath.solver.patch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Independent numerical certificate for the existing constant-coefficient ODE solver.
 * Coefficients in ascending derivative order: a[0]*y+...+a[n]*y^(n)=forcing.
 * Verifies candidate roots from the existing solver; never finds roots and never claims proof.
 * Rejects ill-conditioned cases instead of formatting an untrustworthy formula.
 */
public final class CharacteristicGuard {
    private CharacteristicGuard(){}
    private static final double ROOT_TOL=2e-8, COEFF_TOL=5e-8, INITIAL_TOL=2e-7;
    public static final class Root {
        public final double re,im;
        public final int multiplicity;
        public Root(double re,double im,int m){this.re=re;this.im=im;multiplicity=m;}
    }
    public static final class Certificate {
        public final boolean accepted;
        public final String error, latex, note;
        public final double maxRootResidual,maxCoefficientResidual;
        public final int order, particularPower;
        public final double particularCoefficient;
        private final List<Basis> basis;
        private Certificate(boolean ok,String error,String latex,String note,double root,double coeff,
                int order,int power,double pc,List<Basis> basis){
            accepted=ok;this.error=error;this.latex=latex;this.note=note;maxRootResidual=root;
            maxCoefficientResidual=coeff;this.order=order;particularPower=power;particularCoefficient=pc;
            this.basis=Collections.unmodifiableList(new ArrayList<Basis>(basis));
        }
    }
    public static final class InitialCheck {
        public final boolean accepted;
        public final String message;
        public final double maxResidual;
        private InitialCheck(boolean ok,String msg,double max){accepted=ok;message=msg;maxResidual=max;}
    }
    private static Certificate bad(String s,int n,double residual,double coeff){
        return new Certificate(false,s,null,"Не показывать численное разложение как подтверждённое решение.",residual,coeff,n,0,0,Collections.<Basis>emptyList());
    }

    /** Roots must already be grouped by multiplicity; nonreal roots require both conjugate entries. */
    public static Certificate verify(double[] a,double forcing,List<Root> roots) {
        if(a==null||a.length<3||a.length>9)return bad("Требуется порядок 2–8.",0,Double.NaN,Double.NaN);
        int n=a.length-1;
        if(!finite(forcing)||!finite(a[n])||a[n]==0||roots==null||roots.isEmpty()||roots.size()>n)
            return bad("Неверные коэффициенты или список корней.",n,Double.NaN,Double.NaN);
        double[] monic=new double[n+1];
        for(int i=0;i<=n;i++){monic[i]=a[i]/a[n];if(!finite(a[i])||!finite(monic[i]))return bad("Коэффициенты выходят за численный диапазон.",n,Double.NaN,Double.NaN);}
        int mult=0;double maxRoot=0;
        for(int i=0;i<roots.size();i++){
            Root r=roots.get(i);
            if(r==null||!finite(r.re)||!finite(r.im)||r.multiplicity<1||r.multiplicity>n)return bad("Некорректный корень.",n,maxRoot,Double.NaN);
            double radius=Math.hypot(r.re,r.im);
            if(!finite(radius)||radius>1e8)return bad("Корни слишком велики для надёжной проверки double.",n,maxRoot,Double.NaN);
            mult+=r.multiplicity;
            if(r.im!=0&&Math.abs(r.im)<1e-7*(1+Math.abs(r.re)))return bad("Почти вещественный комплексный корень: требуется более устойчивый расчёт.",n,maxRoot,Double.NaN);
            for(int j=0;j<i;j++){
                Root q=roots.get(j);
                if(Math.hypot(r.re-q.re,r.im-q.im)<1e-6*(1+Math.max(radius,Math.hypot(q.re,q.im))))
                    return bad("Корни неразличимы или дублированы. Сгруппируйте кратность либо откажитесь от формулы.",n,maxRoot,Double.NaN);
            }
            // P and derivatives through m-1 should vanish; derivative m should not vanish.
            for(int j=0;j<r.multiplicity;j++){
                double rr=residual(monic,new C(r.re,r.im),j);
                maxRoot=Math.max(maxRoot,rr);
                if(!finite(rr)||rr>ROOT_TOL)return bad("Численный корень/кратность не проходит проверку невязки.",n,maxRoot,Double.NaN);
            }
            double next=residual(monic,new C(r.re,r.im),r.multiplicity);
            if(!finite(next)||next<1e-8)return bad("Кратность или разделение корней численно ненадёжны.",n,maxRoot,Double.NaN);
        }
        if(mult!=n)return bad("Сумма кратностей не совпадает с порядком.",n,maxRoot,Double.NaN);
        // Verify conjugate pair and then reconstruct all coefficients from supplied factors.
        for(Root r:roots)if(r.im!=0){
            int pairs=0;
            for(Root q:roots)if(q!=r&&q.multiplicity==r.multiplicity&&
              Math.hypot(q.re-r.re,q.im+r.im)<1e-8*(1+Math.hypot(r.re,r.im)))pairs++;
            if(pairs!=1)return bad("Не найден единственный сопряжённый корень той же кратности.",n,maxRoot,Double.NaN);
        }
        C[] p=new C[]{new C(1,0)};
        for(Root r:roots)for(int j=0;j<r.multiplicity;j++){
            C[] q=new C[p.length+1];for(int k=0;k<q.length;k++)q[k]=new C(0,0);
            C neg=new C(-r.re,-r.im);
            for(int k=0;k<p.length;k++){q[k]=q[k].plus(p[k].mul(neg));q[k+1]=q[k+1].plus(p[k]);}
            p=q;
        }
        double maxC=0;
        for(int i=0;i<=n;i++){
            double err=Math.hypot(p[i].re-monic[i],p[i].im)/(1+Math.abs(monic[i]));
            maxC=Math.max(maxC,err);
            if(!finite(err)||err>COEFF_TOL)return bad("Разложение не восстанавливает коэффициенты характеристического многочлена.",n,maxRoot,maxC);
        }

        // Constant forcing: if zero is a characteristic root of multiplicity k,
        // y_p = forcing/(a[k]*k!) * x^k; k=0 includes usual constant particular solution.
        int power=0;double pc=0;
        if(forcing!=0){
            while(power<n&&a[power]==0)power++;
            pc=forcing/a[power]/factorial(power);
            if(!finite(pc)||pc==0)return bad("Частное решение выходит за численный диапазон.",n,maxRoot,maxC);
            double back=(pc*factorial(power))*a[power];
            if(!finite(back)||Math.abs(back-forcing)/(1+Math.abs(forcing))>COEFF_TOL)
                return bad("Не удалось подтвердить постоянную правую часть.",n,maxRoot,maxC);
        }
        List<Basis> basis=new ArrayList<Basis>();
        // One term per real root per multiplicity, two per positive imaginary root per multiplicity.
        for(Root r:roots){
            if(r.im<0)continue;
            for(int k=0;k<r.multiplicity;k++){
                basis.add(new Basis(r.re,r.im,k,false));
                if(r.im>0)basis.add(new Basis(r.re,r.im,k,true));
            }
        }
        if(basis.size()!=n)return bad("Неполный вещественный базис.",n,maxRoot,maxC);
        StringBuilder latex=new StringBuilder("y(x)\\approx ");
        for(int j=0;j<basis.size();j++){
            if(j>0)latex.append("+");
            latex.append("C_{").append(j+1).append("}").append(basis.get(j).latex());
        }
        if(pc!=0){latex.append(pc<0?"-":"+").append(num(Math.abs(pc)));if(power>0)latex.append("\\,").append(xpow(power));}
        return new Certificate(true,null,latex.toString(),
            "Численно проверенный базис: невязки корней, кратности и восстановление коэффициентов в double. Знак ≈ означает численный вывод, не доказательство точных корней. Условия Коши проверяются отдельно.",
            maxRoot,maxC,n,power,pc,basis);
    }

    /** constants are in the same documented order C_1,...,C_n as the generated latex. */
    public static InitialCheck verifyInitial(Certificate c,double x0,double[] initial,double[] constants){
        if(c==null||!c.accepted||!finite(x0)||initial==null||constants==null||
                initial.length!=c.order||constants.length!=c.order)
            return new InitialCheck(false,"Нужен проверенный базис, x₀ и ровно n условий и констант.",Double.NaN);
        for(double v:initial)if(!finite(v))return new InitialCheck(false,"Некорректное начальное условие.",Double.NaN);
        for(double v:constants)if(!finite(v))return new InitialCheck(false,"Некорректная константа решения.",Double.NaN);
        double max=0;
        for(int j=0;j<c.order;j++){
            double s=c.particularCoefficient==0||j>c.particularPower?0:
                c.particularCoefficient*falling(c.particularPower,j)*Math.pow(x0,c.particularPower-j);
            double abs=Math.abs(s);
            for(int k=0;k<c.order;k++){
                double v=constants[k]*c.basis.get(k).derivative(x0,j);
                s+=v;abs+=Math.abs(v);
            }
            double error=Math.abs(s-initial[j])/(1+Math.abs(initial[j]));
            max=Math.max(max,error);
            if(!finite(error)||!finite(abs)||abs>1e10*(1+Math.abs(initial[j]))||error>INITIAL_TOL)
                return new InitialCheck(false,"Условие y^( "+j+" )(x₀) не подтверждено или плохо обусловлено.",max);
        }
        return new InitialCheck(true,"Все начальные условия проверены численно на той же системе базиса.",max);
    }

    private static final class Basis {
        final double re,im;final int k;final boolean sine;
        Basis(double re,double im,int k,boolean sine){this.re=re;this.im=im;this.k=k;this.sine=sine;}
        String latex(){
            StringBuilder t=new StringBuilder();
            if(k>0)t.append("\\,").append(xpow(k));
            if(re!=0)t.append("\\,e^{").append(xarg(re)).append("}");
            if(im!=0)t.append("\\,").append(sine?"\\sin":"\\cos").append("\\left(").append(xarg(im)).append("\\right)");
            return t.toString();
        }
        double derivative(double x,int d){
            C r=new C(re,im),s=new C(0,0);
            for(int j=0;j<=Math.min(d,k);j++){
                double scalar=binomial(d,j)*falling(k,j)*Math.pow(x,k-j);
                s=s.plus(r.power(d-j).scale(scalar));
            }
            double mag=Math.exp(re*x),angle=im*x;
            C value=s.mul(new C(mag*Math.cos(angle),mag*Math.sin(angle)));
            return sine?value.im:value.re;
        }
    }
    private static double residual(double[] a,C z,int derivative){
        int n=a.length-1;C s=new C(0,0);double denom=0,r=Math.hypot(z.re,z.im);
        for(int k=n;k>=derivative;k--){
            double coeff=a[k]*falling(k,derivative);
            s=s.mul(z).plus(new C(coeff,0));denom=denom*r+Math.abs(coeff);
        }
        double value=Math.hypot(s.re,s.im);
        if(!finite(value)||!finite(denom))return Double.POSITIVE_INFINITY;
        return denom==0?(value==0?0:Double.POSITIVE_INFINITY):value/denom;
    }
    private static boolean finite(double v){return !Double.isNaN(v)&&!Double.isInfinite(v);}
    private static double falling(int n,int k){double x=1;for(int j=0;j<k;j++)x*=n-j;return x;}
    private static double factorial(int n){return falling(n,n);}
    private static double binomial(int n,int k){return falling(n,k)/factorial(k);}
    private static String xpow(int k){return k==1?"x":"x^{"+k+"}";}
    private static String xarg(double x){return x==1?"x":x==-1?"-x":num(x)+"x";}
    private static String num(double x){
        if(x==0)return "0";
        String s=Double.toString(x).toLowerCase(Locale.ROOT);
        int at=s.indexOf('e');if(at<0)return s.endsWith(".0")?s.substring(0,s.length()-2):s;
        String m=s.substring(0,at);if(m.endsWith(".0"))m=m.substring(0,m.length()-2);
        return m+"\\cdot 10^{"+Integer.parseInt(s.substring(at+1))+"}";
    }
    private static final class C {
        final double re,im;
        C(double r,double i){re=r;im=i;}
        C plus(C b){return new C(re+b.re,im+b.im);}
        C scale(double a){return new C(re*a,im*a);}
        C mul(C b){return new C(re*b.re-im*b.im,re*b.im+im*b.re);}
        C power(int n){C v=new C(1,0);for(int i=0;i<n;i++)v=v.mul(this);return v;}
    }
}

