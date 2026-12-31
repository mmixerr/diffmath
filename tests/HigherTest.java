import org.diffmath.solver.Solver;
import org.diffmath.solver.Solver.Result;
import java.util.function.DoubleUnaryOperator;

public class HigherTest {
    static int checks;
    static void check(boolean ok,String name){
        if(!ok)throw new AssertionError(name);
        checks++;
    }
    static void bad(String s,Double x,double... values){
        try{ Solver.solveHigher(s,x,values,1);throw new AssertionError("accepted "+s); }
        catch(IllegalArgumentException ex){checks++;}
    }
    static Result result(String s,Double x,double[] values,double r){
        Result a=Solver.solveHigher(s,x,values,r);
        check(!a.finalLatex.isEmpty()&&a.stepLatex.size()==a.steps.size()&&
              a.stepLatex.stream().anyMatch(t->!t.isEmpty()),"missing math "+s);
        check(!a.finalLatex.matches(".*[А-Яа-я].*")&&!a.finalLatex.contains("NaN"),a.finalLatex);
        for(String t:a.stepLatex)balanced(t);
        balanced(a.finalLatex);
        if(Boolean.getBoolean("show"))System.out.println(s+" -> "+a.finalLatex);
        return a;
    }
    static void balanced(String t){
        int depth=0;
        for(char c:t.toCharArray()){
            if(c=='{')depth++;
            if(c=='}'&&--depth<0)throw new AssertionError(t);
        }
        if(depth!=0)throw new AssertionError(t);
    }
    static Result general(String s){return result(s,null,null,1);}
    static void curve(String s,double x,double[] init,double r,DoubleUnaryOperator exact,String type){
        Result a=result(s,x,init,r);
        check(type.equals(a.solutionType),s+" "+a.solutionType);
        double prev=Double.NEGATIVE_INFINITY,err=0;
        for(double[] p:a.points){
            if(p[0]<=prev)throw new AssertionError(s);
            prev=p[0];double y=exact.applyAsDouble(prev);
            err=Math.max(err,Math.abs(y-p[1])/(1+Math.abs(y)));
        }
        check(a.points.length==361&&err<3e-7,s+" count="+a.points.length+" err="+err);
        if(type.equals("explicit"))check(!a.finalLatex.contains("C_"),a.finalLatex);
    }
    public static void main(String[] args){
        for(String s:new String[]{"y'''=0","y‴=0","y″′=0","y^(3)=0","y⁽³⁾=0","d³y/dx³=0","d^3y/dx^3=0","y'''(x)=0","y(x)'''=0"})
            check(Solver.order(s)==3,s);
        check(Solver.order("y'=y^3")==1,"power");
        check(Solver.order("y⁗+y''=0")==4,"quad prime");
        check(Solver.order("y^(8)+y^(6)=0")==8,"8");
        String ex="explicit",num="numeric";
        curve("y'''=6",2,new double[]{8,12,12},2,x->x*x*x,ex);
        curve("y'''-3y''+3y'-y=0",0,new double[]{1,2,5},2,x->(1+x+x*x)*Math.exp(x),ex);
        curve("y'''-6y''+11y'-6y=0",0,new double[]{3,6,14},1,x->Math.exp(x)+Math.exp(2*x)+Math.exp(3*x),ex);
        curve("d⁴y/dx⁴+2y''+y=0",0,new double[]{0,1,0,-3},3,x->x*Math.cos(x),ex);
        curve("y^(4)+y=0",0,new double[]{1,0,0,0},3,x->Math.cos(x/Math.sqrt(2))*Math.cosh(x/Math.sqrt(2)),ex);
        curve("y^(5)+y'''=6",0,new double[]{1,0,-1,6,1},2,x->x*x*x+Math.cos(x),ex);
        curve("y^(6)+3y^(4)+3y''+y=0",0,new double[]{0,0,2,0,-12,0},3,x->x*x*Math.cos(x),ex);
        curve("y^(7)=5040",0,new double[7],1,x->Math.pow(x,7),ex);
        curve("y^(8)-y=0",0,new double[]{1,1,1,1,1,1,1,1},2,Math::exp,ex);
        curve("y'''=x",0,new double[3],2,x->Math.pow(x,4)/24,num);
        curve("y'''=y''^2-36*x^2+6",0,new double[3],.3,x->x*x*x,num);
        curve("x*y'''=y''",1,new double[]{1,3,6},.75,x->x*x*x,num);
        curve("y''=2+x^4-y^2",0,new double[2],.75,x->x*x,num);
        curve("y''' + 400*y'=0",0,new double[]{0,20,0},2,x->Math.sin(20*x),ex);
        curve("y'''-y=2",1,new double[]{-1,1,1},2,x->Math.exp(x-1)-2,ex);
        curve("y⁗-2y‴+2y″-2y′+y=0",0,new double[]{1,1,1,3},2,x->x*Math.exp(x)+Math.cos(x),ex);
        curve("y^(5)-2y⁗+2y‴-4y″+y′-2y=0",0,new double[]{1,2,6,8,12},1,x->Math.exp(2*x)+x*Math.sin(x),ex);
        curve("y'''=1e-16*y",0,new double[]{1,0,0},1,x->1,num);
        curve("y'''=0.25*y'",0,new double[]{1,.5,.25},1,x->Math.exp(x/2),ex);
        check(general("y'=y*(1-y)").solutionType.equals(ex),"logistic");
        check(general("y'=x/y").finalLatex.contains("\\pm \\sqrt"),"two branches");
        check(result("y'=x/y",0.,new double[]{-1},1).finalLatex.contains("-\\sqrt"),"negative square root");
        check(result("y'=y^2",0.,new double[]{1},.5).finalLatex.contains("\\frac"),"power");
        check(result("y'''=6",0.,new double[3],1).finalLatex.endsWith("=x^{3}"),"cubic result");
        check(result("y''+y=0",0.,new double[]{1,0},1).finalLatex.endsWith("=\\cos \\left(x\\right)"),"compact cosine");
        check(general("y'''=0").stepLatex.get(0).contains("^{(3)}"),"third derivative TeX");
        check(general("y'''=0").stepLatex.stream().anyMatch(t->t.contains("r^{3}")),"polynomial TeX");
        Result p=result("(x-0.503)*y'''=1",0.,new double[3],1);
        check(p.points[p.points.length-1][0]<.503,"pole");
        check(general("y^(8)=0").finalLatex.contains("C_{8}"),"8 constants");
        check(general("y'''-3y''+3y'-y=0").finalLatex.contains("^{2}"),"repeated");
        check(general("y⁗+2y''+y=0").finalLatex.contains("\\sin"),"complex");
        check(general("y'=x*y").finalLatex.contains("\\frac"),"fraction");
        check(general("y'=sin(y)").solutionType.equals("implicit"),"implicit");
        check(general("y'=x^2").finalLatex.contains("x^{3}"),"integrated power");
        check(general("y'=y+x*y^2").finalLatex.contains("y\\left(x\\right)"),"Bernoulli");
        check(result("y'+x*y=sin(x)",1.,new double[]{2},1).finalLatex.contains("\\int _{1}^{x}"),"integral");
        check(result("y'=y*(1-y)",0.,new double[]{1},1).solutionType.equals(ex),"constant");
        check(result("y''+y=0",0.,new double[]{1,0},1).finalLatex.contains("\\cos"),"cos");
        for(String s:new String[]{"y^(9)=0","y'''''''''=0","d³y/dx²=0","d^10y/dx^10=0","y^(0)=0","y'''=A","z=0","y'''=java.lang.Runtime()","y'''=y'''","y'''=x","y'''=sin(y)","x*y'''=0","(y''')^2=1","y^(4)=1/0","y^3=0","y'''=1e30*y"})bad(s,null);
        bad("y'''=0",0.,1,2);
        bad("y'''=0",0.,1,2,3,4);
        bad("y'''=0",null,1,2,3);
        bad("y'''=0",0.);
        bad("y'''=0",0.,0,0,Double.NaN);
        bad("y'''=ln(x)",0.,1,0,0);
        bad("x*y'''=1",0.,0,0,0);
        bad("y'''=0/x",0.,0,0,0);
        bad("sin(y''')=0",0.,0,0,0);
        System.out.println("HigherTest: "+checks+" checks passed");
    }
}
