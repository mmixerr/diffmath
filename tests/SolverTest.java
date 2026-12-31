import org.diffmath.solver.Solver;
import org.diffmath.solver.Solver.Result;
import java.util.function.DoubleUnaryOperator;

public class SolverTest {
    static int checks, failures;
    static void check(boolean ok,String name){
        checks++;
        if(!ok){failures++;System.out.println("FAIL "+name);}
    }
    static Result iv(String eq,double x,double y,Double d,double r){
        return Solver.solve(eq,x,y,d,r);
    }
    static Result general(String eq){return Solver.solve(eq,null,null,null,2);}
    static void reject(String eq,Double x,Double y,Double d){
        try{ Solver.solve(eq,x,y,d,2);check(false,eq); }
        catch(IllegalArgumentException expected){checks++;}
    }
    static void curve(String eq,double x,double y,Double d,double r,DoubleUnaryOperator exact){
        Result s=iv(eq,x,y,d,r);
        double prev=Double.NEGATIVE_INFINITY,err=0;
        for(double[] p:s.points){
            if(p[0]<=prev)throw new AssertionError(eq);
            prev=p[0];
            double v=exact.applyAsDouble(prev);
            err=Math.max(err,Math.abs(p[1]-v)/(1+Math.abs(v)));
        }
        check(s.points.length==361&&err<2e-7,eq+" points="+s.points.length+" err="+err);
    }
    static void stop(String eq,double pole){
        double[][] p=iv(eq,0,1,null,2).points;
        check(p.length>181&&p[p.length-1][0]<pole,eq+" pole");
    }
    // Independent midpoint integration with a much finer fixed grid.
    static double reference(double x){
        double h=x/4096,y=1;
        for(int j=0;j<4096;j++){
            double mid=y+h*(1+Math.sin(j*h*y))/2;
            y+=h*(1+Math.sin((j+.5)*h*mid));
        }
        return y;
    }
    public static void main(String[] args){
        reject("y'=1/x",0.,1.,null);
        reject("y'=sqrt(-1)",null,null,null);
        reject("y'=0/x",0.,1.,null);
        reject("y'=y",1.,null,null);
        reject("z+y=0",null,null,null);
        check(iv("y'=y*(1-y)",0,1,null,2).answer.contains("y(x) = 1"),"equilibrium");
        stop("y'=1/(x-0.503)",.503);
        stop("y'=1/(x-0.503)^2",.503);
        stop("y'=tan(x)",Math.PI/2);
        stop("y'=y^2",1);
        stop("y'=0/(x-0.503)",.503);
        double[][] p=iv("(x-0.503)*y'=y",0,1,null,1).points;
        check(p[p.length-1][0]<.503,"leading pole");
        curve("d²y/dx²+400*y=0",0,1,0.,3,x->Math.cos(20*x));
        curve("y'+2*x*y=2*x",1,3,null,2,x->1+2*Math.exp(1-x*x));
        curve("y'=x*y",0,1,null,3,x->Math.exp(x*x/2));
        curve("y'+2*y=4",0,1,null,2,x->2-Math.exp(-2*x));
        curve("y''-3*y'+2*y=0",1,3,4.,2,x->2*Math.exp(x-1)+Math.exp(2*(x-1)));
        curve("y″-2y′+y=3",2,4,3.,2,x->3+(1+2*(x-2))*Math.exp(x-2));
        curve("d^2y/dx^2+2dy/dx=6",2,5,4.,2,x->5+3*(x-2)+(1-Math.exp(-2*(x-2)))/2);
        curve("y''(x)=4",2,5,4.,2,x->5+4*(x-2)+2*(x-2)*(x-2));
        curve("y(x)'' + 2y' + 5y=10",1,3,1.,2,x->2+Math.exp(1-x)*(Math.cos(2*(x-1))+Math.sin(2*(x-1))));
        curve("x y′ + y = x²",2,3,null,1,x->x*x/3+10/(3*x));
        curve("dy/dx=y*(1-y)",0,.5,null,3,x->1/(1+Math.exp(-x)));
        curve("y'=y+x*y^2",0,1,null,.5,x->1/(1-x));
        curve("y'=y+x*y^2",0,0,null,1,x->0);
        curve("y'=sin(x*y)+1",0,1,null,.25,x->reference(x));
        curve("y'=-x^2+2^3^2",0,0,null,1,x->512*x-x*x*x/3);
        curve("y′=1e-3*x+0,5",0,0,null,1,x->.0005*x*x+.5*x);
        curve("y'=x+y^2-x^4+ x",0,0,null,1,x->x*x);
        check(general("y'=y+x*y^2").kind.contains("Бернулли"),"Bernoulli");
        check(general("y'=y*(1-y)").answer.contains("y(x) = 0"),"zero");
        check(general("y'=y*(1-y)").answer.contains("y(x) = 1"),"one");
        check(general("y'=y^2-1").answer.contains("y(x) = -1"),"quadratic");
        check(general("y'=x*y").answer.contains("x²/2"),"primitive");
        check(iv("y'=exp(x)",1,2,null,1).answer.contains("exp((1))"),"primitive with exponential");
        check(iv("y'+2*x*y=sin(x)",1,2,null,1).answer.contains("μ(t)"),"linear IVP");
        check(general("y''+1e-16*y=0").answer.contains("sin"),"small roots");
        check(general("y'=1/x").points.length>1,"regular example");
        check(iv("y'=sin(x*y)+1",0,1,null,1).answer.contains("≈"),"numeric table");
        reject("y''=x",null,null,null);
        reject("x*y''+y=0",null,null,null);
        reject("y''+y=0",0.,1.,null);
        reject("y'=sin(x*y)+1",null,null,null);
        reject("y'=1/0",null,null,null);
        reject("y'=ln(x)",-1.,1.,null);
        reject("y'=tan(x)",Math.PI/2,1.,null);
        reject("y'^2=x",0.,1.,null);
        reject("y'''=0",null,null,null);
        reject("y'=System.exit(1)",null,null,null);
        reject("y'=y=1",null,null,null);
        reject("y'=1",Double.NaN,1.,null);
        reject("y'=x",null,null,0.);
        reject("y'=x",0.,1.,1.);
        reject("y'="+"(".repeat(90)+"x"+")".repeat(90),null,null,null);
        check(general("y'=y*(1-y)").answer.contains("ln|y| − ln|"),"partial fractions");
        check(general("y'=x/y").answer.contains("y²/2"),"reciprocal");
        check(!general("y*y'=y^3").answer.contains("y(x) = 0"),"singular equilibrium");
        check(iv("y''-3*y'+2*y=0",1,3,4.,1).answer.contains("1·exp(2·(x−(1))) + (2)·exp(1·(x−(1)))"),"distinct constants");
        check(iv("y''-2*y'+y=3",2,4,3.,1).answer.contains("(1 + (2)·(x−(2)))"),"double constants");
        check(iv("y''+2*y'+5*y=10",1,3,1.,1).answer.contains("1·cos(2·(x−(1))) + (1)·sin"),"complex constants");
        check(iv("y'=y+x*y^2",0,-1,null,.5).answer.contains("y < 0"),"negative branch");
        check(iv("y'=x^2+y^2",0,1,null,1).steps.stream().anyMatch(t->t.contains("k₄")),"RK4 method");
        check(iv("y'=x",0,1,null,1).steps.stream().anyMatch(t->t.contains("Проверка")),"substitution");
        check(general("y'=1e-12*y").answer.contains("1.0e-12"),"small coefficient");
        System.out.println(checks+" cases, "+failures+" failed");
        if(failures!=0)throw new AssertionError();
    }
}


