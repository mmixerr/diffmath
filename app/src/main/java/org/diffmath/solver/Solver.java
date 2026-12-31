package org.diffmath.solver;
import java.util.*;
import java.math.BigInteger;
import java.math.BigDecimal;
import org.diffmath.solver.patch.CharacteristicGuard;

public final class Solver {
    public static final class Result {
        public final String kind, answer;
        public final List<String> steps;
        public final double[][] points;
        public final String graphNote;
        public final String finalLatex,solutionType;
        public final List<String> stepLatex;
        Result(String k,String a,List<String> s,double[][] pts,String note){kind=k;answer=a;steps=s;points=pts;graphNote=note;
            MathSteps math=s instanceof MathSteps?(MathSteps)s:null;
            stepLatex=math==null?Collections.nCopies(s.size(),""):new ArrayList<>(math.formulas);
            solutionType=math==null?"unsupported":math.type;
            finalLatex=math==null?"":math.result;
        }
    }
    // Internal derivative tokens are generated only after lowercasing user input.
    private static final String JET="ydzABCDEF";
    static String derivative(int k){return k==0?"y":k==1?"y′":k==2?"y″":"y⁽"+k+"⁾";}
    static final class E {
        final String op; final double n; final E a,b;
        E(String op,double n,E a,E b){this.op=op;this.n=n;this.a=a;this.b=b;}
        boolean is(String o){return op.equals(o);}
        boolean num(){return is("n");}
        boolean zero(){return num()&&n==0;}
        boolean one(){return num()&&n==1;}
        int deps(){if(op.length()==1&&JET.contains(op))return bit(op.charAt(0));switch(op){case "x":return 1;case "y":return 2;case "d":return 4;case "z":return 8;case "n":return 0;default:return (a==null?0:a.deps())|(b==null?0:b.deps());}}
        double eval(double x,double y,double d,double z){return eval(x,y,d,z,null);}
        double eval(double x,double y,double d,double z,double[] jet){
            if(jet!=null&&op.length()==1&&JET.contains(op))return jet[JET.indexOf(op)];
            double u=a==null?0:a.eval(x,y,d,z,jet),v=b==null?0:b.eval(x,y,d,z,jet);switch(op){
            case "n":return n;case "x":return x;case "y":return y;case "d":return d;case "z":return z;
            case "+":return u+v;case "-":return u-v;case "*":return u*v;case "/":return u/v;case "^":return Math.pow(u,v);case "neg":return -u;
            case "sin":return Math.sin(u);case "cos":return Math.cos(u);case "tan":return Math.abs(Math.cos(u))<1e-14?Double.NaN:Math.tan(u);case "exp":return Math.exp(u);case "ln":return Math.log(u);case "sqrt":return Math.sqrt(u);case "abs":return Math.abs(u);default:throw new IllegalArgumentException("Неизвестная операция");}}
        String f(){if(op.length()==1&&JET.contains(op))return derivative(JET.indexOf(op));switch(op){case "n":return fmt(n);case "x":case "y":return op;case "d":return "y′";case "z":return "y″";case "neg":return "−("+a.f()+")";case "+":return "("+a.f()+" + "+b.f()+")";case "-":return "("+a.f()+" − "+b.f()+")";case "*":return "("+a.f()+" · "+b.f()+")";case "/":return "("+a.f()+" / "+b.f()+")";case "^":return "("+a.f()+")^("+b.f()+")";default:return op+"("+a.f()+")";}}
    }
    static E n(double x){ if(!Double.isFinite(x))throw new IllegalArgumentException("Недопустимая числовая константа"); return new E("n",x,null,null);}
    static E v(String x){return new E(x,0,null,null);}
    static E u(String op,E a){if(op.equals("neg")){if(a.zero())return a;if(a.is("neg"))return a.a;}E r=new E(op,0,a,null);if(a.num()){double k=r.eval(0,0,0,0);return n(k);}return r;}
    static E b(String op,E a,E b){
        if(op.equals("+")){if(a.zero())return b;if(b.zero())return a;}
        if(op.equals("-")){if(b.zero())return a;if(a.zero())return u("neg",b);if(a.f().equals(b.f()))return n(0);}
        if(op.equals("*")){if(a.zero()||b.zero())return n(0);if(a.one())return b;if(b.one())return a;}
        if(op.equals("/")){if(b.zero())throw new IllegalArgumentException("Деление на ноль");if(a.zero())return n(0);if(b.one())return a;}
        if(op.equals("^")){if(b.zero())return n(1);if(b.one())return a;}
        E r=new E(op,0,a,b);if(a.num()&&b.num()){double k=r.eval(0,0,0,0);return n(k);} return r;
    }
    static E plus(E a,E b){return b("+",a,b);}static E sub(E a,E b){return b("-",a,b);}
    static E mul(E a,E b){return b("*",a,b);}static E div(E a,E b){return b("/",a,b);}
    static E neg(E a){return u("neg",a);}
    static String fmt(double v){
        if(!Double.isFinite(v))throw new IllegalArgumentException("Число вне диапазона вычислений");
        if(v==0)return "0";
        if(Math.abs(v)<1e15 && v==Math.rint(v))return Long.toString((long)v);
        return Double.toString(v).replace("E","e");
    }
    public static String normalize(String s){return s.trim().toLowerCase(Locale.ROOT)
        .replace("−","-").replace("–","-").replace("×","*").replace("·","*").replace("÷","/").replace("⁰","^0").replace("¹","^1").replace("²","^2").replace("³","^3")
        .replace("′","'").replace("’","'").replace("″","''").replaceAll("\\s+","")
        .replace("y(x)","y").replace("y''","z").replace("y'","d")
        .replaceAll("d\\^?2y/dx\\^?2(?![0-9])","z").replace("dy/dx","d")
        .replace("d(x)","d").replace("z(x)","z")
        .replace("π","pi").replace("√","sqrt").replace("tg(","tan(").replace("log(","ln(").replace(',','.').replaceAll("\\s+","");}
    static final class Parser {
        final String s; int p, depth;
        Parser(String s){this.s=s;}
        boolean eat(char c){if(p<s.length()&&s.charAt(p)==c){p++;return true;}return false;}
        E parse(){if(s.isEmpty())throw bad();E e=add();if(p!=s.length())throw bad();return e;}
        IllegalArgumentException bad(){return new IllegalArgumentException("Проверьте формулу около позиции "+(p+1)+": "+s.substring(Math.min(p,s.length()),Math.min(p+16,s.length())));}
        // Keep the original operation tree until domain restrictions are recorded.
        E raw(String op,E a,E b){return new E(op,0,a,b);}
        E add(){E r=term();while(true){if(eat('+'))r=raw("+",r,term());else if(eat('-'))r=raw("-",r,term());else return r;}}
        boolean starts(){if(p>=s.length())return false;char c=s.charAt(p);return c=='('||Character.isLetter(c)||Character.isDigit(c)||c=='.';}
        E term(){E r=unary();while(true){if(eat('*'))r=raw("*",r,unary());else if(eat('/'))r=raw("/",r,unary());else if(starts())r=raw("*",r,unary());else return r;}}
        E unary(){if(++depth>80)throw new IllegalArgumentException("Формула слишком глубоко вложена");try{if(eat('+'))return unary();if(eat('-'))return raw("neg",unary(),null);E e=atom();if(eat('^'))return raw("^",e,unary());return e;}finally{depth--;}}
        E atom(){if(eat('(')){E r=add();if(!eat(')'))throw bad();return r;} if(p>=s.length())throw bad();
            char c=s.charAt(p);
            if(Character.isDigit(c)||c=='.'){int q=p;while(p<s.length()&&(Character.isDigit(s.charAt(p))||s.charAt(p)=='.'))p++;if(p<s.length()&&s.charAt(p)=='e'&&s.substring(p).matches("e[+-]?[0-9].*")){p++;if(!eat('+'))eat('-');while(p<s.length()&&Character.isDigit(s.charAt(p)))p++;}try{return n(Double.parseDouble(s.substring(q,p)));}catch(NumberFormatException e){throw bad();}}
            for(String fn:new String[]{"sqrt","sin","cos","tan","exp","ln","abs"}){if(s.startsWith(fn,p)){p+=fn.length();if(!eat('('))throw bad();E e=add();if(!eat(')'))throw bad();return raw(fn,e,null);}}
            if(s.startsWith("pi",p)){p+=2;return n(Math.PI);}if(c=='e'){p++;return n(Math.E);}
            if("xydzABCDEF".indexOf(c)>=0){p++;return v(String.valueOf(c));}throw bad();
        }
    }
    static E simplify(E e){
        if(e.a==null)return e;
        E a=simplify(e.a);
        return e.b==null?u(e.op,a):b(e.op,a,simplify(e.b));
    }
    static E parse(String s){return new Parser(s).parse();}
    static int bit(char k){return k=='x'?1:2<<JET.indexOf(k);}
    static E[] affine(E e,char k){
        if((e.deps()&bit(k))==0)return new E[]{n(0),e};
        if(e.is(String.valueOf(k)))return new E[]{n(1),n(0)};
        if(e.is("neg")){E[] r=affine(e.a,k);return r==null?null:new E[]{neg(r[0]),neg(r[1])};}
        if(e.is("+")||e.is("-")){E[] A=affine(e.a,k),B=affine(e.b,k);return A==null||B==null?null:new E[]{b(e.op,A[0],B[0]),b(e.op,A[1],B[1])};}
        if(e.is("*")){if((e.a.deps()&bit(k))==0){E[] r=affine(e.b,k);return r==null?null:new E[]{mul(e.a,r[0]),mul(e.a,r[1])};}if((e.b.deps()&bit(k))==0){E[] r=affine(e.a,k);return r==null?null:new E[]{mul(e.b,r[0]),mul(e.b,r[1])};}}
        if(e.is("/")&&(e.b.deps()&bit(k))==0){E[] r=affine(e.a,k);return r==null?null:new E[]{div(r[0],e.b),div(r[1],e.b)};}
        return null;
    }
    static E[] separate(E e){
        int bits=e.deps();if((bits&~1)==0)return new E[]{e,n(1)};if((bits&~2)==0)return new E[]{n(1),e};
        if(e.is("neg")){E[] r=separate(e.a);return r==null?null:new E[]{neg(r[0]),r[1]};}
        if(e.is("*")||e.is("/")){E[] A=separate(e.a),B=separate(e.b);return A==null||B==null?null:new E[]{b(e.op,A[0],B[0]),b(e.op,A[1],B[1])};}
        if(e.is("+")||e.is("-")){E[] A=separate(e.a),B=separate(e.b);if(A!=null&&B!=null){if(A[0].f().equals(B[0].f()))return new E[]{A[0],b(e.op,A[1],B[1])};if(A[1].f().equals(B[1].f()))return new E[]{b(e.op,A[0],B[0]),A[1]};}}
        return null;
    }
    static String integral(E e,char k){
        String X=String.valueOf(k);
        if((e.deps()&bit(k))==0)return e.zero()?"0":e.one()?X:e.f()+" · "+X;
        if(e.is(X))return X+"²/2";
        if(e.is("neg")){String a=integral(e.a,k);return a==null?null:"−("+a+")";}
        if(e.is("+")||e.is("-")){String a=integral(e.a,k),b=integral(e.b,k);return a==null||b==null?null:"("+a+" "+e.op+" "+b+")";}
        if(e.is("*")){if((e.a.deps()&bit(k))==0){String z=integral(e.b,k);return z==null?null:e.a.f()+" · ("+z+")";}if((e.b.deps()&bit(k))==0){String z=integral(e.a,k);return z==null?null:e.b.f()+" · ("+z+")";}}
        if(e.is("/")&&(e.b.deps()&bit(k))==0){String z=integral(e.a,k);return z==null?null:"("+z+") / "+e.b.f();}
        if(e.is("/")&&e.a.num()){
            if(e.b.is("/")&&e.b.a.num())return integral(mul(div(e.a,e.b.a),e.b.b),k);
            if(k=='y'&&e.b.is("*")){
                E[] l=affine(e.b.a,k),r=affine(e.b.b,k);
                if(l!=null&&r!=null&&e.b.deps()==2){
                    double det=c(l[0])*c(r[1])-c(l[1])*c(r[0]);
                    if(det!=0&&Double.isFinite(det))
                        return fmt(e.a.n/det)+" · (ln|"+e.b.a.f()+"| − ln|"+e.b.b.f()+"|)";
                }
            }
            E[] a=affine(e.b,k);if(a!=null&&a[0].num()&&!a[0].zero()&&a[1].deps()==0)return fmt(e.a.n/a[0].n)+" · ln|"+e.b.f()+"|";
            if(e.b.is("^")&&e.b.a.is(X)&&e.b.b.num()){double k1=-e.b.b.n;return k1==-1?fmt(e.a.n)+"·ln|"+X+"|":fmt(e.a.n/(k1+1))+" · "+X+"^("+fmt(k1+1)+")";}
        }
        if(e.is("^")&&e.a.is(X)&&e.b.num()){double v=e.b.n;return v==-1?"ln|"+X+"|":X+"^("+fmt(v+1)+") / "+fmt(v+1);}
        if(e.is("sin")||e.is("cos")||e.is("exp")){E[] a=affine(e.a,k);if(a!=null&&a[0].num()&&!a[0].zero()&&a[1].deps()==0){String h=e.is("sin")?"−cos":e.is("cos")?"sin":"exp";return h+"("+e.a.f()+") / "+a[0].f();}}
        return null;
    }
    static String i(E e,char k){String z=integral(e,k);return z==null?"∫["+e.f()+"] d"+k:z;}
    static boolean constant(E e){return e.deps()==0&&Double.isFinite(e.eval(0,0,0,0));}
    static double c(E e){return e.eval(0,0,0,0);}
    static String signs(double x){return x<0?" − "+fmt(-x):" + "+fmt(x);}

    // Restrictions must survive cancellations such as 0/x and y/y.
    static final class Domain {
        final E left,right;
        final List<E> barriers=new ArrayList<>();
        final Set<String> rules=new LinkedHashSet<>();
        Domain(E l,E r){left=l;right=r;scan(l);scan(r);}
        void scan(E e){
            if(e.a==null)return;
            scan(e.a);
            if(e.b!=null)scan(e.b);
            if(e.is("/"))nonzero(simplify(e.b));
            if(e.is("tan"))nonzero(u("cos",simplify(e.a)));
            if(e.is("ln")||e.is("sqrt"))rules.add(e.a.f()+(e.is("ln")?" > 0":" ≥ 0"));
            if(e.is("^")){
                E k=simplify(e.b);
                if(k.num()&&k.n<0)nonzero(simplify(e.a));
                if(!k.num()||k.n!=Math.rint(k.n))rules.add(e.f()+" определена в ℝ");
            }
        }
        void nonzero(E a){
            if(a.zero())throw new IllegalArgumentException("Нулевой знаменатель или коэффициент при производной");
            if(a.num())return;
            if(a.is("*")||a.is("/")){nonzero(a.a);nonzero(a.b);return;}
            if(a.is("neg")||a.is("abs")||a.is("sqrt")||a.is("^")){nonzero(a.a);return;}
            barriers.add(a);
            rules.add(a.f()+" ≠ 0");
        }
        void describe(List<String> steps){
            if(!rules.isEmpty())steps.add("Решаем на интервалах, где "+join(", ",rules)+". Вырожденные точки требуют отдельного анализа.");
        }
        boolean valid(double x,double y,double d,double z, double[] signs){
            return valid(x,y,d,z,signs,null);
        }
        boolean valid(double x,double y,double d,double z,double[] signs,double[] jet){
            if(!Double.isFinite(y)||!Double.isFinite(d)||!Double.isFinite(z))return false;
            for(int j=0;j<barriers.size();j++){
                double v=barriers.get(j).eval(x,y,d,z,jet);
                if(v==0||!Double.isFinite(v))return false;
                if(signs!=null){
                    if(signs[j]!=0&&(signs[j]>0)!=(v>0))return false;
                    signs[j]=v;
                }
            }
            double l=left.eval(x,y,d,z,jet),r=right.eval(x,y,d,z,jet);
            return Double.isFinite(l)&&Double.isFinite(r)&&Math.abs(l-r)<=1e-8*Math.max(1,Math.max(Math.abs(l),Math.abs(r)));
        }
    }
    static String fixed(E e,char k,double from){
        String end=String.valueOf(k);
        String h=integral(e,k);
        if(h!=null)return "("+h+") − ("+h.replace("exp","EXP").replace(end,"("+fmt(from)+")").replace("EXP","exp")+")";
        return "∫["+fmt(from)+", "+end+"] ("+e.f().replace("exp","EXP").replace(end,"t").replace("EXP","exp")+") dt";
    }
    // Only form coefficients when the expression is structurally quadratic or simpler.
    static double[] polynomial(E e){
        if(e.num())return new double[]{e.n,0,0};
        if(e.is("y"))return new double[]{0,1,0};
        if(e.a==null)return null;
        double[] a=polynomial(e.a);
        if(a==null)return null;
        if(e.is("neg"))return new double[]{-a[0],-a[1],-a[2]};
        if(e.b==null)return null;
        double[] b=polynomial(e.b);
        if(b==null)return null;
        if(e.is("+")||e.is("-")){
            for(int j=0;j<3;j++)a[j]+=e.is("+")?b[j]:-b[j];
            return a;
        }
        if(e.is("^")&&e.b.num()&&e.b.n==2)b=a;
        else if(!e.is("*"))return null;
        if(a[2]*b[2]!=0||a[2]*b[1]!=0||a[1]*b[2]!=0)return null;
        return new double[]{a[0]*b[0],a[0]*b[1]+a[1]*b[0],a[0]*b[2]+a[1]*b[1]+a[2]*b[0]};
    }
    static void roots(E e,Set<Double> values){
        double[] p=polynomial(e);
        if(p!=null&&p[2]!=0){
            double delta=p[1]*p[1]-4*p[0]*p[2];
            if(delta>=0){
                double t=-.5*(p[1]+Math.copySign(Math.sqrt(delta),p[1]));
                values.add(t==0?0:t/p[2]);
                if(t!=0)values.add(p[0]==0?0:p[0]/t);
            }
            return;
        }
        E[] a=affine(e,'y');
        if(a!=null&&!a[0].zero()){
            double root=-c(a[1])/c(a[0]);
            if(Double.isFinite(root))values.add(root==0?0:root);
        }else if(e.is("*")){roots(e.a,values);roots(e.b,values);}
        else if(e.is("/")||e.is("neg")||e.is("abs")||e.is("sqrt")||
                (e.is("^")&&e.b.num()&&e.b.n>0))roots(e.a,values);
    }
    static String equilibria(E B,Domain domain){
        Set<Double> values=new LinkedHashSet<>();
        roots(B,values);
        List<String> lines=new ArrayList<>();
        for(double y:values){
            if(!Double.isFinite(y)||B.eval(0,y,0,0)!=0)continue;
            boolean ok=true;
            for(E a:domain.barriers)if((a.deps()&1)==0&&a.eval(0,y,0,0)==0)ok=false;
            if(ok)lines.add("y(x) = "+fmt(y));
        }
        return lines.isEmpty()?"":"\nПостоянные решения в исходной области определения — "+join(", ",lines)+".";
    }

    // Recognize a sum of x-dependent multiples of y and y^m.
    static E[] bernoulli(E f){
        E[] terms={n(0),n(0),n(0)};
        return collect(f,n(1),terms)&&!terms[1].zero()&&!terms[0].zero()?terms:null;
    }
    static boolean collect(E f,E factor,E[] terms){
        if(f.is("neg"))return collect(f.a,neg(factor),terms);
        if(f.is("+")||f.is("-"))return collect(f.a,factor,terms)&&collect(f.b,f.is("-")?neg(factor):factor,terms);
        if(f.is("*")&&(f.a.deps()&2)==0)return collect(f.b,mul(factor,f.a),terms);
        if(f.is("*")&&(f.b.deps()&2)==0)return collect(f.a,mul(factor,f.b),terms);
        if(f.is("/")&&(f.b.deps()&2)==0)return collect(f.a,div(factor,f.b),terms);
        if(f.is("y")){terms[0]=plus(terms[0],factor);return true;}
        if(!f.is("^")||!f.a.is("y")||!f.b.num())return false;
        double m=f.b.n;
        if(m<2||m>100||m!=Math.rint(m)||(!terms[2].zero()&&terms[2].n!=m))return false;
        terms[2]=f.b;
        terms[1]=plus(terms[1],factor);
        return true;
    }
    static String solveBernoulli(E[] terms,MathSteps steps,boolean initial,double X,double Y){
        E A=terms[0],B=terms[1],k=n(1-terms[2].n);
        String power="y^("+k.f()+")";
        steps.add("Получаем y′ = A(x)y + B(x)yⁿ, где A = "+A.f()+", B = "+B.f()+", n = "+terms[2].f()+".");
        steps.add("При y ≠ 0 положим v = "+power+". Тогда v′ = (1−n)y⁻ⁿy′ = (1−n)(Av+B).");
        steps.math("v = "+power);
        steps.add("Умножаем на μ = exp(∫(n−1)A dx). Получаем (μv)′ = (1−n)μB.");
        steps.math("(μv)′ = ("+k.f()+")·μ·("+B.f()+")");
        steps.add("Проверка. Деление v′ на (1−n)y⁻ⁿ возвращает Ay + Byⁿ. При y ≡ 0 правая часть равна нулю в области определения.");
        String ans="μ(x) = exp("+i(mul(neg(k),A),'x')+")\n"+power+" = [C + ("+k.f()+")·∫ μ(x)·"+B.f()+" dx] / μ(x)\nТакже y(x) = 0, если допустимо.";
        if(initial){
            if(Y==0){steps.finish("y(x) = 0");return ans+"\nПри заданном условии y(x) = 0."; }
            ans+="\nВыбираем ветвь "+(Y>0?"y > 0":"y < 0")+" через начальную точку\n"
                +power+" = [μ("+fmt(X)+")·("+fmt(Y)+")^("+k.f()+") + ("+k.f()+")·∫["+fmt(X)+", x] μ(t)·"+B.f().replace("exp","EXP").replace("x","t").replace("EXP","exp")+" dt] / μ(x)";
        }
        int m=(int)-k.n;
        String[] lines=ans.split("\n");
        String v=lines[initial?lines.length-1:1];
        String def="v(x)"+v.substring(v.indexOf(" = "));
        String branch=initial?(Y<0?"-":""):m%2==0?"±":"sgn(v(x))·";
        String base=!initial&&m%2==0?"v(x)":"abs(v(x))";
        String explicit=m==1?"y(x) = 1/v(x)":"y(x) = "+branch+"1/("+base+")^(1/"+m+")";
        steps.result=tex(lines[0])+"\\qquad "+tex(def)+"\\qquad "+tex(explicit)
            +(!initial&&m%2==0?",\\ v(x)>0":",\\ v(x)\\ne 0")+(!initial?"\\qquad y(x)=0":"");
        return ans+"\n"+def+"\n"+explicit+(initial?" на ветви через начальную точку.":m%2==0?" при v(x) > 0.":" при v(x) ≠ 0.");
    }

    public static Result solve(String input,Double x0,Double y0,Double dy0,double radius){
        if(input==null||input.length()>400)throw new IllegalArgumentException("Введите уравнение длиной до 400 символов");
        String tokens=input.toLowerCase(Locale.ROOT).replaceAll("\\s+","").replace("²","^2")
            .replaceAll("d\\^?2y/dx\\^?2|dy/dx","");
        if(tokens.contains("z")||tokens.contains("d"))throw new IllegalArgumentException("Для производных используйте y′, y″, dy/dx или d²y/dx².");
        String s=normalize(input);int eq=s.indexOf('=');if(eq<0||s.indexOf('=',eq+1)>=0)throw new IllegalArgumentException("Введите уравнение с одним знаком =, например y'=x*y");
        E left=parse(s.substring(0,eq)),right=parse(s.substring(eq+1)),e=sub(simplify(left),simplify(right));
        Domain domain=new Domain(left,right);
        if((x0==null)!=(y0==null)||dy0!=null&&x0==null)throw new IllegalArgumentException("Заполните x₀ и y₀ вместе.");
        if(!Double.isFinite(radius)||radius<=0)throw new IllegalArgumentException("Радиус должен быть положительным.");
        boolean initial=x0!=null&&y0!=null;
        double X=initial?x0:0,Y=initial?y0:1,D=dy0==null?0:dy0;
        if(!Double.isFinite(X)||!Double.isFinite(Y)||!Double.isFinite(D)||Math.abs(X)>1e8||Math.abs(Y)>1e8||Math.abs(D)>1e8)throw new IllegalArgumentException("Некорректные начальные условия");
        radius=Math.max(.1,Math.min(20,radius));
        if(((left.deps()|right.deps())&8)!=0)return second(domain,e,X,Y,D,radius,initial,dy0!=null);
        if(dy0!=null)throw new IllegalArgumentException("Для первого порядка оставьте поле y′₀ пустым.");
        E[] d=affine(e,'d');
        if(d==null||d[0].zero())throw new IllegalArgumentException("Поддерживаются явные ОДУ первого порядка и линейные ОДУ второго порядка с постоянными коэффициентами. Не удалось однозначно выделить y′.");
        domain.nonzero(d[0]);
        E F=div(neg(d[1]),d[0]);if((F.deps()&~3)!=0)throw new IllegalArgumentException("Не удалось выделить y′");
        MathSteps steps=new MathSteps();
        steps.add("Выделяем первую производную: y′ = "+F.f()+". Коэффициент при y′ должен быть ненулевым; сохраняйте исходную область определения.");
        steps.math("y′ = "+F.f());
        domain.describe(steps);
        if(initial&&!domain.valid(X,Y,F.eval(X,Y,0,0),0,null))throw invalidStart();
        E[] bern;
        E[] lin=affine(F,'y');
        String kind,answer;
        if(lin!=null && (lin[0].deps()&~1)==0 && (lin[1].deps()&~1)==0){
            E A=lin[0],B=lin[1],P=neg(A);
            if(B.zero()&&!A.zero()){
                kind="Разделяющиеся переменные";steps.add("При y ≠ 0: dy/y = "+A.f()+" dx.");String g=i(A,'x');steps.add("Интегрируем: ln|y| = "+g+" + C.");
                steps.math("ln|y| = "+g+" + C");
                answer="y(x) = C·exp("+g+"), включая C = 0, если допустимо";
                if(initial)answer+="\nПри заданном условии y(x) = "+(Y==0?"0":fmt(Y)+"·exp("+fixed(A,'x',X)+")");
                steps.finish(initial?"y(x) = "+(Y==0?"0":fmt(Y)+"·exp("+fixed(A,'x',X)+")"):"y(x) = C·exp("+g+")");
                steps.add("Проверка подстановкой. Производная C·exp(G) равна G′·y = "+A.f()+"·y. При C = 0 получаем y ≡ 0 там, где оно допустимо.");
            } else if(A.zero()){
                kind="Непосредственное интегрирование";steps.add("Правая часть не зависит от y. Интегрируем по x.");
                answer="y(x) = "+i(B,'x')+" + C";
                if(initial)answer+="\nПри заданном условии y(x) = "+fmt(Y)+" + "+fixed(B,'x',X);
                steps.finish("y(x) = "+(initial?fmt(Y)+" + "+fixed(B,'x',X):i(B,'x')+" + C"));
                steps.add("Проверка. Производная первообразной равна "+B.f()+", производная C равна нулю.");
            } else {
                kind="Линейное ОДУ первого порядка";steps.add("Приводим к виду y′ + p(x)y = q(x): p = "+P.f()+", q = "+B.f()+".");String j=i(P,'x');
                steps.math("y′ + ("+P.f()+")·y = "+B.f());
                steps.add("Интегрирующий множитель μ(x) = exp("+j+").");
                steps.math("μ(x) = exp("+j+")");
                steps.add("Умножаем на μ: (μy)′ = μ·q. Интегрируем и делим на μ.");
                steps.math("(μy)′ = μ·q");
                if(constant(A)&&constant(B)&&Double.isFinite(c(B)/c(A))&&Math.abs(c(B)/c(A))<1e12){
                    double a=c(A),bb=c(B),ys=-bb/a;
                    answer="y(x) = "+fmt(ys)+" + C·exp("+fmt(a)+"·x)";
                    if(initial)answer+="\ny(x) = "+fmt(ys)+" + ("+fmt(Y-ys)+")·exp("+fmt(a)+"·(x−("+fmt(X)+")))";
                }else{answer="y(x) = [C + ∫ exp("+j+") · "+B.f()+" dx] / exp("+j+")";
                    if(initial)answer+="\nμ(x) = exp("+j+")\ny(x) = ["+fmt(Y)+"·μ("+fmt(X)+") + ∫["+fmt(X)+", x] μ(t)·"+B.f().replace("exp","EXP").replace("x","t").replace("EXP","exp")+" dt] / μ(x)";}
                steps.finish(answer.substring(answer.lastIndexOf("y(x) = ")));
                if(initial&&answer.contains("μ(t)"))steps.result=tex("μ(x) = exp("+j+")")+"\\qquad "+steps.result;
                steps.add("Проверка. Так как μ′ = pμ, производная числителя μq даёт y′ = q − py после деления по правилу производной частного.");
            }
        }else{
            E[] sep=separate(F);
            if(sep!=null&&!sep[1].zero()){
                kind="Разделяющиеся переменные";E A=sep[0],B=sep[1];steps.add("Записываем y′ = A(x)·B(y), где A = "+A.f()+", B = "+B.f()+".");
                steps.math("y′ = ("+A.f()+")·("+B.f()+")");
                steps.add("Для B(y) ≠ 0 разделяем переменные: dy/("+B.f()+") = "+A.f()+" dx.");
                steps.math("dy/("+B.f()+") = "+A.f()+" dx");
                steps.add("Интегрируем обе части. На выбранной ветви B(y) сохраняет знак.");
                answer=i(div(n(1),B),'y')+" = "+i(A,'x')+" + C";
                steps.add("Это неявное решение на интервале, где выражения определены. Корни B(y)=0 отдельно дают постоянные решения, если исходное уравнение определено.");
                steps.type="implicit";
                steps.finish(answer);
                String constants=equilibria(B,domain);
                answer+=constants;
                if(!initial&&!constants.isEmpty())steps.result+="\\qquad "+tex(constants.substring(constants.indexOf("y(x)"),constants.length()-1));
                steps.add("Проверка. Дифференцируя неявное равенство, получаем y′/B(y) = A(x). Для постоянного решения обе части исходного вида y′ = A·B равны нулю.");
                if(initial){
                    if(B.eval(X,Y,0,0)==0)answer+="\nУсловию удовлетворяет y(x) = "+fmt(Y)+". Единственность в нуле B требует отдельной проверки.";
                    else answer+="\nДля ветви через начальную точку\n"+fixed(div(n(1),B),'y',Y)+" = "+fixed(A,'x',X);
                    if(B.eval(X,Y,0,0)==0){steps.type="explicit";steps.finish("y(x) = "+fmt(Y));}
                    else steps.finish(answer.substring(answer.lastIndexOf('\n')+1));
                }
                if(!initial||B.eval(X,Y,0,0)!=0){
                    String G=initial?fixed(A,'x',X):i(A,'x');
                    String explicit=null;
                    boolean logistic=B.is("*")&&B.a.is("y")&&B.b.is("-")&&B.b.a.one()&&B.b.b.is("y");
                    if(logistic){
                        String k=initial?"((1 − ("+fmt(Y)+")) / ("+fmt(Y)+"))":"C";
                        explicit="y(x) = 1/(1 + "+k+"·exp(−("+G+")))";
                        steps.add("Для ненулевой ветви (1−y)/y меняется пропорционально exp(−G), где G′ = A. Выражаем y и исключаем нули знаменателя.");
                    }else if(B.is("^")&&B.a.is("y")&&B.b.num()&&B.b.n==2){
                        explicit="y(x) = 1/("+(initial?"(1 / ("+fmt(Y)+"))":"C")+" − ("+G+"))";
                        steps.add("Производная 1/y равна −A(x). Обращаем полученное выражение там, где знаменатель не равен нулю.");
                    }else if(B.is("/")&&B.a.one()&&B.b.is("y")){
                        explicit="y(x) = "+(initial?(Y<0?"-":""):"±")+"sqrt("+(initial?"("+fmt(Y)+")²":"C")+" + 2·("+G+"))";
                        steps.add("Из (y²)′ = 2A(x) извлекаем корень. Подкоренное выражение строго положительно, знак сохраняется на ветви.");
                    }
                    if(explicit!=null){
                        steps.type="explicit";steps.finish(explicit);
                        answer+="\n"+explicit;
                        if(!initial&&constants.contains("y(x) = 0")){
                            steps.result+="\\qquad y(x)=0";
                            answer+="\nТакже y(x) = 0 в исходной области определения.";
                        }
                    }
                }
            } else if((bern=bernoulli(F))!=null){
                kind="Уравнение Бернулли";
                answer=solveBernoulli(bern,steps,initial,X,Y);
            } else {
                if(!initial)throw new IllegalArgumentException("Для этого нелинейного ОДУ аналитический метод не распознан. Укажите x₀ и y₀ для численного решения.");
                kind="Численное решение (Рунге–Кутта 4)";steps.add("Аналитический метод из поддерживаемых не найден.");
                steps.add("Используем начальное условие y("+fmt(X)+") = "+fmt(Y)+", интегрируем y′ = F(x,y) с четырьмя оценками наклона на шаге.");
                answer="";
            }
        }
        double[][] pts=graph(F,domain,X,Y,0,radius,false);
        if(!initial&&pts.length<2){
            for(double trial:new double[]{1,-1,2,-2}){
                double[][] other=graph(F,domain,trial,Y,0,radius,false);
                if(other.length>pts.length){pts=other;X=trial;}
                if(pts.length>1)break;
            }
        }
        if(answer.isEmpty()){
            if(pts.length<2)throw new IllegalArgumentException("Не удалось сделать устойчивый шаг из начальной точки.");
            steps.add("На шаге h берём k₁ = F(x,y), k₂ = F(x+h/2,y+hk₁/2), k₃ = F(x+h/2,y+hk₂/2), k₄ = F(x+h,y+hk₃).");
            steps.math("k₁ = F(x,y)");
            steps.add("Приращение равно h(k₁+2k₂+2k₃+k₄)/6. Сравниваем целый шаг с двумя половинными и при необходимости уменьшаем h.");
            steps.math("h·(k₁+2k₂+2k₃+k₄)/6");
            steps.numeric(pts);
            answer=table(pts);
        }
        String note=graphNote(pts,initial,X,Y,0,false);
        return new Result(kind,answer,steps,pts,note);
    }

    static Result second(Domain domain,E e,double X,double Y,double D,double radius,boolean initial,boolean dInitial){
        if(initial&&!dInitial)throw new IllegalArgumentException("Для ОДУ второго порядка нужны начальные y₀ и y′₀.");
        E[] z=affine(e,'z');if(z==null||z[0].zero()||!constant(z[0]))throw new IllegalArgumentException("Поддерживаются линейные ОДУ второго порядка с постоянными коэффициентами.");
        E[] d=affine(z[1],'d');if(d==null||!constant(d[0]))throw new IllegalArgumentException("Коэффициент при y′ должен быть постоянным.");
        E[] y=affine(d[1],'y');if(y==null||!constant(y[0])||!constant(y[1]))throw new IllegalArgumentException("Для второго порядка поддерживаются постоянные коэффициенты и постоянная правая часть.");
        double a=c(d[0])/c(z[0]),b=c(y[0])/c(z[0]),q=-c(y[1])/c(z[0]);double delta=a*a-4*b;
        if(!Double.isFinite(q)||!Double.isFinite(delta))throw new IllegalArgumentException("Слишком большие коэффициенты");
        MathSteps steps=new MathSteps();domain.describe(steps);steps.add("Нормируем: y″"+signs(a)+"·y′"+signs(b)+"·y = "+fmt(q)+".");
        steps.math("y″"+signs(a)+"·y′"+signs(b)+"·y = "+fmt(q));
        steps.add("Для однородной части характеристическое уравнение: r²"+signs(a)+"·r"+signs(b)+" = 0. D = "+fmt(delta)+".");
        steps.math("r²"+signs(a)+"·r"+signs(b)+" = 0");
        String hom,part="";double p0=0,p1=0;boolean repeated=delta==0; double r1=0,r2=0,alpha=-a/2,beta=0;
        if(repeated){r1=alpha;hom="(C₁ + C₂·x)·exp("+fmt(r1)+"·x)";steps.add("Двойной корень r = "+fmt(r1)+".");}
        else if(delta>0){r1=(-a-Math.copySign(Math.sqrt(delta),a))/2;r2=b/r1;hom="C₁·exp("+fmt(r1)+"·x) + C₂·exp("+fmt(r2)+"·x)";steps.add("Два вещественных корня: "+fmt(r1)+" и "+fmt(r2)+".");}
        else{beta=Math.sqrt(-delta)/2;hom="exp("+fmt(alpha)+"·x)·[C₁·cos("+fmt(beta)+"·x) + C₂·sin("+fmt(beta)+"·x)]";steps.add("Комплексные корни: "+fmt(alpha)+" ± "+fmt(beta)+"i.");}
        if(q!=0){if(b!=0){p0=q/b;part=" + ("+fmt(p0)+")";}else if(a!=0){p0=q/a*X;p1=q/a;part=" + ("+fmt(q/a)+")·x";}else{p0=q*X*X/2;p1=q*X;part=" + ("+fmt(q/2)+")·x²";}steps.add("Добавляем частное решение постоянной правой части: "+part.substring(3)+".");}
        String ans="y(x) = "+hom+part;
        if(initial){double yx=Y-p0,dx=D-p1;String h;String t="(x−("+fmt(X)+"))";
            if(repeated){h="("+fmt(yx)+" + ("+fmt(dx-r1*yx)+")·"+t+")·exp("+fmt(r1)+"·"+t+")";}
            else if(delta>0){double C1=(dx-r2*yx)/(r1-r2),C2=(r1*yx-dx)/(r1-r2);h=fmt(C1)+"·exp("+fmt(r1)+"·"+t+") + ("+fmt(C2)+")·exp("+fmt(r2)+"·"+t+")";}
            else{double C2=(dx-alpha*yx)/beta;h="exp("+fmt(alpha)+"·"+t+")·["+fmt(yx)+"·cos("+fmt(beta)+"·"+t+") + ("+fmt(C2)+")·sin("+fmt(beta)+"·"+t+")]";}
            steps.add("Пишем y = u(x−x₀) + yₚ(x), где yₚ — частное решение (ноль при q = 0). Тогда u(0) = "+fmt(yx)+", u′(0) = "+fmt(dx)+".");
            steps.add(repeated?"Из u(0) = C₁ и u′(0) = rC₁ + C₂ находим обе постоянные.":delta>0?"Решаем систему C₁ + C₂ = u(0), r₁C₁ + r₂C₂ = u′(0).":"Решаем систему C₁ = u(0), αC₁ + βC₂ = u′(0), где r = α ± iβ.");
            ans+="\nПри заданных начальных условиях:\ny(x) = "+h+part;
        }
        steps.add("Проверка. При подстановке exp(rx) получаем (r² + ar + b)exp(rx) = 0. "+(repeated?"Для x·exp(rx) дополнительный множитель 2r+a тоже равен нулю. ":delta<0?"Берём действительную и мнимую части решения. ":"")+(q==0?"":b!=0?"Для yₚ = q/b остаётся b·yₚ = q.":a!=0?"Для yₚ = qx/a имеем a·yₚ′ = q.":"Для yₚ = qx²/2 имеем yₚ″ = q."));
        E F=sub(sub(n(q),mul(n(a),v("d"))),mul(n(b),v("y")));double[][] pts=graph(F,domain,X,Y,D,radius,true);
        if(initial&&pts.length==0)throw invalidStart();
        steps.finish(ans.substring(ans.lastIndexOf("y(x) = ")));
        if(initial){
            List<Mode> modes=new ArrayList<>();
            if(repeated){
                modes.add(new Mode(new Z(r1,0),0,false));
                modes.add(new Mode(new Z(r1,0),1,false));
            }else if(delta>0){
                modes.add(new Mode(new Z(r1,0),0,false));
                modes.add(new Mode(new Z(r2,0),0,false));
            }else{
                modes.add(new Mode(new Z(alpha,beta),0,false));
                modes.add(new Mode(new Z(alpha,beta),0,true));
            }
            int m=b!=0?0:a!=0?1:2;
            double value=q/(m==0?b:m==1?a:1);
            double[] cs=constants(modes,new double[]{Y,D},m,value);
            if(cs!=null)steps.finish(solution(modes,cs,shifted(X),m,value/factorial(m),true));
        }
        return new Result("Линейное ОДУ второго порядка",ans,steps,pts,graphNote(pts,initial,X,Y,D,true));
    }

    private static final class Equation {
        final E left,right,expr;
        final int order;
        final String legacy;
        Equation(String input){
            if(input==null||input.length()>400)throw new IllegalArgumentException("Введите уравнение длиной до 400 символов");
            String s=input.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Z}]+","")
                .replace("′","'").replace("’","'").replace("″","''").replace("‴","'''").replace("⁗","''''")
                .replace("y(x)","y").replace("⁽","^(").replace("⁾",")");
            String supers="⁰¹²³⁴⁵⁶⁷⁸⁹";
            StringBuilder ascii=new StringBuilder();
            for(int i=0;i<s.length();i++){
                int k=supers.indexOf(s.charAt(i));
                if(k<0)ascii.append(s.charAt(i));
                else{
                    if((i==0||supers.indexOf(s.charAt(i-1))<0)&&!ascii.toString().endsWith("^("))ascii.append('^');
                    ascii.append(k);
                }
            }
            s=ascii.toString();
            java.util.regex.Matcher m=java.util.regex.Pattern.compile(
                "d(?:\\^?([0-9]+))?y/dx(?:\\^?([0-9]+))?|y\\^\\(([0-9]+)\\)|y('+)"
            ).matcher(s);
            StringBuffer buf=new StringBuffer();
            int highest=0;
            while(m.find()){
                String count=m.group(3);
                if(m.group().startsWith("d")){
                    String numerator=m.group(1)==null?"1":m.group(1),denominator=m.group(2)==null?"1":m.group(2);
                    if(!numerator.equals(denominator))throw new IllegalArgumentException("Порядки в числителе и знаменателе производной различаются.");
                    count=numerator;
                }
                int k=count!=null?(count.length()==1?count.charAt(0)-'0':99):m.group(4)!=null?m.group(4).length():1;
                if(k<1||k>8)throw new IllegalArgumentException("Поддерживаются производные порядков от 1 до 8.");
                highest=Math.max(highest,k);
                m.appendReplacement(buf,String.valueOf((char)('G'+k)));
            }
            m.appendTail(buf);
            s=buf.toString();
            if(s.contains("z")||s.contains("d")||highest==0)throw new IllegalArgumentException("Укажите производную, например y′, y‴ или d³y/dx³.");
            for(int k=1;k<=8;k++){
                String token=String.valueOf((char)('G'+k));
                s=s.replace(token+"(x)",token).replace(token,String.valueOf(JET.charAt(k)));
            }
            order=highest;
            legacy=s.replace("d","y'").replace("z","y''");
            // normalize() lowercases its argument. Preserve generated upper-case tokens.
            s=s.replace("−","-").replace("–","-").replace("×","*").replace("·","*").replace("÷","/")
                .replace("π","pi").replace("√","sqrt").replace("tg(","tan(").replace("log(","ln(").replace(',','.');
            int eq=s.indexOf('=');
            if(eq<0||s.lastIndexOf('=')!=eq)throw new IllegalArgumentException("Введите уравнение с одним знаком =.");
            left=parse(s.substring(0,eq));
            right=parse(s.substring(eq+1));
            expr=sub(simplify(left),simplify(right));
            if((expr.deps()&bit(JET.charAt(order)))==0)throw new IllegalArgumentException("Старшая производная сократилась.");
        }
    }
    public static int order(String input){return new Equation(input).order;}

    public static Result solveHigher(String input,Double x0,double[] initialValues,double radius){
        Equation eq=new Equation(input);
        int n=eq.order;
        boolean iv=initialValues!=null&&initialValues.length!=0;
        if(iv!=(x0!=null)||iv&&initialValues.length!=n)
            throw new IllegalArgumentException("Задайте x₀ и ровно "+n+" начальных значений от y до "+derivative(n-1)+" или оставьте все поля пустыми.");
        if(!Double.isFinite(radius)||radius<=0)throw new IllegalArgumentException("Радиус должен быть положительным.");
        double X=iv?x0:0;
        if(!Double.isFinite(X)||Math.abs(X)>1e8)throw invalidStart();
        double[] start=new double[n+1];
        if(iv){
            for(int j=0;j<n;j++){
                if(!Double.isFinite(initialValues[j])||Math.abs(initialValues[j])>1e8)throw invalidStart();
                start[j]=initialValues[j];
            }
        }else start[0]=1;
        if(n==1)return solve(eq.legacy,x0,iv?start[0]:null,null,radius);
        if(n==2&&(!iv||linear(eq)!=null))return solve(eq.legacy,x0,iv?start[0]:null,iv?start[1]:null,radius);
        E[] split=affine(eq.expr,JET.charAt(n));
        if(split==null||split[0].zero())throw new IllegalArgumentException("Не удалось однозначно выделить "+derivative(n)+".");
        Domain domain=new Domain(eq.left,eq.right);
        domain.nonzero(split[0]);
        E rhs=div(neg(split[1]),split[0]);
        MathSteps steps=new MathSteps();
        steps.add("Выделяем старшую производную. "+derivative(n)+" = "+rhs.f()+".");
        steps.math(derivative(n)+" = "+rhs.f());
        domain.describe(steps);
        double[] coefficients=linear(eq);
        String formula=coefficients==null?null:analytic(coefficients,n,steps,iv?start:null,X);
        if(formula==null&&!iv)throw new IllegalArgumentException(coefficients==null?
            "Для этого уравнения задайте x₀ и все "+n+" начальных значений. Аналитически поддерживаются постоянные коэффициенты и постоянная правая часть.":
            "Не удалось надёжно проверить характеристические корни. Задайте начальные условия для численного решения.");
        return evolve(rhs,domain,start,X,Math.min(20,Math.max(.1,radius)),iv,formula,steps);
    }
    // Ascending coefficients followed by the constant right-hand side.
    static double[] linear(Equation eq){
        E rest=eq.expr;
        double[] p=new double[eq.order+2];
        for(int j=eq.order;j>=0;j--){
            E[] a=affine(rest,JET.charAt(j));
            if(a==null||!constant(a[0]))return null;
            p[j]=c(a[0]);
            rest=a[1];
        }
        if(!constant(rest)||p[eq.order]==0)return null;
        p[eq.order+1]=-c(rest);
        return p;
    }

    // Primitive integer polynomials let us detect multiplicity before approximating roots.
    static BigInteger[] primitive(BigInteger[] a){
        int n=a.length;
        while(n>0&&a[n-1].signum()==0)n--;
        a=Arrays.copyOf(a,n);
        if(n==0)return a;
        BigInteger g=BigInteger.ZERO;
        for(BigInteger x:a)g=g.gcd(x);
        if(a[n-1].signum()<0)g=g.negate();
        for(int i=0;i<n;i++)a[i]=a[i].divide(g);
        return a;
    }
    static BigInteger[] gcdPoly(BigInteger[] a,BigInteger[] b){
        while(b.length>0){
            while(a.length>=b.length){
                int j=a.length-b.length;
                BigInteger v=a[a.length-1],w=b[b.length-1];
                BigInteger[] r=new BigInteger[a.length];
                for(int i=0;i<a.length;i++){
                    r[i]=a[i].multiply(w);
                    if(i>=j)r[i]=r[i].subtract(b[i-j].multiply(v));
                }
                a=primitive(r);
            }
            BigInteger[] tmp=a;a=b;b=tmp;
        }
        return a;
    }
    static BigInteger[] quotient(BigInteger[] a,BigInteger[] b){
        a=a.clone();
        BigInteger[] q=new BigInteger[a.length-b.length+1];
        for(int j=q.length-1;j>=0;j--){
            q[j]=a[j+b.length-1].divide(b[b.length-1]);
            for(int i=0;i<b.length;i++)a[i+j]=a[i+j].subtract(q[j].multiply(b[i]));
        }
        for(BigInteger r:a)if(r.signum()!=0)throw new ArithmeticException();
        return primitive(q);
    }
    static final class Z {
        final double re,im;
        Z(double a,double b){re=a;im=b;}
        Z plus(Z b){return new Z(re+b.re,im+b.im);}
        Z minus(Z b){return new Z(re-b.re,im-b.im);}
        Z mul(Z b){return new Z(re*b.re-im*b.im,re*b.im+im*b.re);}
        Z div(Z b){
            double t=b.re*b.re+b.im*b.im;
            return new Z((re*b.re+im*b.im)/t,(im*b.re-re*b.im)/t);
        }
        double abs(){return Math.hypot(re,im);}
    }
    static Z at(double[] p,Z x){
        Z v=new Z(0,0);
        for(int i=p.length-1;i>=0;i--)v=v.mul(x).plus(new Z(p[i],0));
        return v;
    }
    static final class Root {
        final Z value;
        final int count;
        Root(Z z,int m){value=z;count=m;}
    }
    static boolean distinct(BigInteger[] a,int count,List<Root> out){
        if(a.length<=1)return true;
        if(a[0].signum()==0){
            out.add(new Root(new Z(0,0),count));
            return distinct(Arrays.copyOfRange(a,1,a.length),count,out);
        }
        int n=a.length-1;
        double[] p=new double[n+1];
        double radius=1;
        for(int i=0;i<=n;i++){
            p[i]=a[i].doubleValue()/a[n].doubleValue();
            if(i<n)radius=Math.max(radius,2*Math.pow(Math.abs(p[i]),1.0/(n-i)));
        }
        if(!(radius<=1e6)||Math.abs(p[0])<1e-14)return false;
        Z[] z=new Z[n];
        for(int j=0;j<n;j++){
            double angle=2*Math.PI*(j+.29)/n;
            z[j]=new Z(radius*Math.cos(angle),radius*Math.sin(angle));
        }
        // Durand–Kerner on a square-free monic factor.
        for(int iter=0;iter<200;iter++){
            double max=0;
            for(int j=0;j<n;j++){
                Z denom=new Z(1,0);
                for(int k=0;k<n;k++)if(j!=k)denom=denom.mul(z[j].minus(z[k]));
                Z delta=at(p,z[j]).div(denom);
                z[j]=z[j].minus(delta);
                max=Math.max(max,delta.abs()/(1+z[j].abs()));
            }
            if(!Double.isFinite(max))return false;
            if(max<1e-14)break;
            if(iter==199)return false;
        }
        for(int j=0;j<n;j++){
            double tol=1e-7*(1+z[j].abs());
            for(int k=0;k<j;k++)if(z[j].minus(z[k]).abs()<tol)return false;
            if(Math.abs(z[j].im)<1e-12*(1+z[j].abs())){
                double x=z[j].re;
                if(Math.abs(x-Math.rint(x))<1e-13&&at(p,new Z(Math.rint(x),0)).abs()==0)x=Math.rint(x);
                out.add(new Root(new Z(x,0),count));
            }else if(z[j].im>0){
                Z partner=new Z(z[j].re,-z[j].im);
                boolean paired=false;
                for(Z q:z)if(q.minus(partner).abs()<1e-10*(1+q.abs()))paired=true;
                if(!paired)return false;
                double x=z[j].re,y=z[j].im;
                if(at(p,new Z(Math.rint(x),Math.rint(y))).abs()==0&&
                   Math.hypot(x-Math.rint(x),y-Math.rint(y))<1e-12){
                    x=Math.rint(x);y=Math.rint(y);
                }
                out.add(new Root(new Z(x,y),count));
            }
        }
        return true;
    }
    static List<Root> spectrum(double[] p,int n){
        BigInteger[] a=new BigInteger[n+1];
        int scale=0;
        for(int j=0;j<=n;j++)scale=Math.max(scale,BigDecimal.valueOf(p[j]).scale());
        if(scale>24)return null;
        for(int j=0;j<=n;j++){
            if(Math.abs(p[j])>1e24)return null;
            a[j]=BigDecimal.valueOf(p[j]).movePointRight(scale).toBigIntegerExact();
        }
        a=primitive(a);
        BigInteger[] derivative=new BigInteger[n];
        for(int j=1;j<=n;j++)derivative[j-1]=a[j].multiply(BigInteger.valueOf(j));
        BigInteger[] g=gcdPoly(a,primitive(derivative)),w=quotient(a,g);
        List<Root> roots=new ArrayList<>();
        for(int m=1;w.length>1&&m<=n;m++){
            BigInteger[] h=gcdPoly(w,g);
            if(!distinct(quotient(w,h),m,roots))return null;
            w=h;g=quotient(g,h);
        }
        double[] rebuilt={1};
        for(Root r:roots){
            Z z=r.value;
            double[] factor=z.im==0?new double[]{-z.re,1}:new double[]{z.re*z.re+z.im*z.im,-2*z.re,1};
            for(int k=0;k<r.count;k++){
                double[] next=new double[rebuilt.length+factor.length-1];
                for(int i=0;i<rebuilt.length;i++)for(int j=0;j<factor.length;j++)next[i+j]+=rebuilt[i]*factor[j];
                rebuilt=next;
            }
        }
        if(rebuilt.length!=n+1)return null;
        double[] monic=new double[n+1];
        for(int i=0;i<=n;i++){
            monic[i]=p[i]/p[n];
            if(!(Math.abs(rebuilt[i]-monic[i])<=1e-9*Math.max(1e-12,Math.abs(monic[i]))+1e-13))return null;
        }
        for(Root r:roots){
            double[] q=monic.clone();
            for(int j=0;j<r.count;j++){
                double bound=0;
                for(int i=q.length-1;i>=0;i--)bound=bound*r.value.abs()+Math.abs(q[i]);
                if(!(at(q,r.value).abs()<=1e-10*bound))return null;
                for(int i=1;i<q.length;i++)q[i-1]=i*q[i];
                q=Arrays.copyOf(q,q.length-1);
            }
        }
        return roots;
    }

    static String power(String x,int k){return k==0?"1":k==1?x:x+"^"+k;}
    static int factorial(int k){int f=1;for(int j=2;j<=k;j++)f*=j;return f;}
    static String multiple(double v,String x){
        if(x.isEmpty())return fmt(v);
        return (v==1?"":v==-1?"-":fmt(v)+"·")+x;
    }
    static String shifted(double x){return x==0?"x":"(x"+signs(-x)+")";}
    static final class Mode {
        final Z z;
        final int k;
        final boolean sine;
        Mode(Z z,int k,boolean sine){this.z=z;this.k=k;this.sine=sine;}
        double initial(int j){
            if(j<k)return 0;
            Z w=new Z(factorial(j)/factorial(j-k),0);
            for(int i=k;i<j;i++)w=w.mul(z);
            return sine?w.im:w.re;
        }
        String term(String x){
            List<String> factors=new ArrayList<>();
            if(k!=0)factors.add(power(x,k));
            if(z.re!=0)factors.add("exp("+multiple(z.re,x)+")");
            if(z.im!=0)factors.add((sine?"sin(":"cos(")+multiple(z.im,x)+")");
            return join("·",factors);
        }
    }
    static double[] constants(List<Mode> modes,double[] start,int m,double value){
        int n=modes.size();
        double[][] a=new double[n][n+1];
        for(int i=0;i<n;i++){
            for(int j=0;j<n;j++)a[i][j]=modes.get(j).initial(i);
            a[i][n]=start[i]-(i==m?value:0);
        }
        for(int k=0;k<n;k++){
            int best=k;
            for(int i=k+1;i<n;i++)if(Math.abs(a[i][k])>Math.abs(a[best][k]))best=i;
            double[] tmp=a[k];a[k]=a[best];a[best]=tmp;
            double pivot=a[k][k];
            if(Math.abs(pivot)<1e-11)return null;
            for(int j=k;j<=n;j++)a[k][j]/=pivot;
            for(int i=0;i<n;i++)if(i!=k){
                double t=a[i][k];
                for(int j=k;j<=n;j++)a[i][j]-=t*a[k][j];
            }
        }
        double[] c=new double[n];
        double scale=0;
        for(int i=0;i<n;i++)scale=Math.max(scale,Math.abs(a[i][n]));
        for(int i=0;i<n;i++){
            double v=a[i][n];
            c[i]=Math.abs(v)<2e-15*scale?0:BigDecimal.valueOf(v).round(new java.math.MathContext(14)).doubleValue();
        }
        for(int i=0;i<n;i++){
            double sum=i==m?value:0,abs=Math.abs(sum);
            for(int j=0;j<n;j++){
                double v=modes.get(j).initial(i)*c[j];
                sum+=v;abs+=Math.abs(v);
            }
            if(!(Math.abs(sum-start[i])<=1e-10*(Math.abs(start[i])+Math.ulp(scale)*1e12))||abs>1e10*(1+Math.abs(start[i])))return null;
        }
        return c;
    }
    // Exact decimal arithmetic distinguishes a genuine exact decimal basis from a
    // numerical spectrum whose coefficients are only represented approximately.
    static final class DecimalComplex {
        final BigDecimal re,im;
        DecimalComplex(BigDecimal re,BigDecimal im){this.re=re;this.im=im;}
        static DecimalComplex from(double re,double im){return new DecimalComplex(BigDecimal.valueOf(re),BigDecimal.valueOf(im));}
        DecimalComplex mul(DecimalComplex o){return new DecimalComplex(re.multiply(o.re).subtract(im.multiply(o.im)),re.multiply(o.im).add(im.multiply(o.re)));}
        DecimalComplex add(BigDecimal x){return new DecimalComplex(re.add(x),im);}
        boolean zero(){return re.signum()==0&&im.signum()==0;}
    }
    static boolean exactFamily(double[] p,int n,List<Root> roots,int m,double part){
        try{
            BigDecimal rhs=BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(p[m])).multiply(BigDecimal.valueOf(factorial(m)));
            if(rhs.compareTo(BigDecimal.valueOf(p[n+1]))!=0)return false;
            for(Root r:roots){
                DecimalComplex z=DecimalComplex.from(r.value.re,r.value.im);
                BigDecimal[] q=new BigDecimal[n+1];for(int i=0;i<=n;i++)q[i]=BigDecimal.valueOf(p[i]);
                for(int j=0;j<r.count;j++){
                    DecimalComplex v=DecimalComplex.from(0,0);
                    for(int i=q.length-1;i>=0;i--)v=v.mul(z).add(q[i]);
                    if(!v.zero())return false;
                    for(int i=1;i<q.length;i++)q[i-1]=q[i].multiply(BigDecimal.valueOf(i));
                    q=Arrays.copyOf(q,q.length-1);
                }
            }
            return true;
        }catch(ArithmeticException ex){return false;}
    }
    static boolean exactInitial(List<Mode> modes,double[] c,double[] start,int m,double part){
        try{
            for(int j=0;j<modes.size();j++){
                BigDecimal sum=j==m?BigDecimal.valueOf(part).multiply(BigDecimal.valueOf(factorial(m))):BigDecimal.ZERO;
                for(int k=0;k<modes.size();k++){
                    Mode mode=modes.get(k);
                    if(j<mode.k)continue;
                    DecimalComplex w=DecimalComplex.from(factorial(j)/factorial(j-mode.k),0),z=DecimalComplex.from(mode.z.re,mode.z.im);
                    for(int i=mode.k;i<j;i++)w=w.mul(z);
                    sum=sum.add((mode.sine?w.im:w.re).multiply(BigDecimal.valueOf(c[k])));
                }
                if(sum.compareTo(BigDecimal.valueOf(start[j]))!=0)return false;
            }
            return true;
        }catch(ArithmeticException ex){return false;}
    }
    static String solution(List<Mode> modes,double[] c,String x,int m,double part,boolean exact){
        List<String> terms=new ArrayList<>();
        for(int j=0;j<modes.size();j++){
            if(c!=null&&c[j]==0)continue;
            String h=modes.get(j).term(x);
            terms.add(c==null?"C"+(j+1)+(h.isEmpty()?"":"·"+h):multiple(c[j],h));
        }
        if(part!=0)terms.add(multiple(part,m==0?"":power(x,m)));
        return (exact?"y(x) = ":"y(x) ≈ ")+(terms.isEmpty()?"0":join(" + ",terms).replace(" + -"," − "));
    }
    static String analytic(double[] p,int n,MathSteps steps,double[] start,double X){
        List<Root> roots;
        try{roots=spectrum(p,n);}catch(ArithmeticException ex){return null;}
        if(roots==null)return null;
        List<CharacteristicGuard.Root> verifiedRoots=new ArrayList<>();
        for(Root root:roots){
            verifiedRoots.add(new CharacteristicGuard.Root(root.value.re,root.value.im,root.count));
            if(root.value.im!=0)verifiedRoots.add(new CharacteristicGuard.Root(root.value.re,-root.value.im,root.count));
        }
        CharacteristicGuard.Certificate certificate=CharacteristicGuard.verify(Arrays.copyOf(p,n+1),p[n+1],verifiedRoots);
        if(!certificate.accepted)return null;
        int m=0;
        while(p[m]==0)m++;
        double value=p[n+1]/p[m],part=value/factorial(m);
        if(!Double.isFinite(value)||p[n+1]!=0&&part==0)return null;
        List<Mode> modes=new ArrayList<>();
        List<String> details=new ArrayList<>();
        for(Root r:roots){
            Z z=r.value;
            details.add(fmt(z.re)+(z.im==0?"":" ± "+fmt(z.im)+"i")+" (кратность "+r.count+")");
            for(int j=0;j<r.count;j++){
                modes.add(new Mode(z,j,false));
                if(z.im!=0)modes.add(new Mode(z,j,true));
            }
        }
        double[] c=start==null?null:constants(modes,start,m,value);
        if(start!=null){
            if(c==null)return null;
            // Existing Mode basis uses the shifted argument t=x−x₀; its initial point is t=0.
            // CharacteristicGuard basis ordering mirrors Mode (real, then sine for each positive-imaginary root).
            CharacteristicGuard.InitialCheck checked=CharacteristicGuard.verifyInitial(certificate,0,Arrays.copyOf(start,n),c);
            if(!checked.accepted)return null;
        }
        boolean exact=exactFamily(p,n,roots,m,part);
        boolean exactCauchy=start!=null&&exact&&exactInitial(modes,c,start,m,part);
        StringBuilder poly=new StringBuilder("P(r) = ");
        for(int k=n;k>=0;k--)if(p[k]!=0)poly.append(k==n?fmt(p[k]):signs(p[k])).append(k==0?"":"·"+power("r",k));
        steps.add("Подставляем y = exp(rx) в однородное уравнение и сокращаем экспоненту. "+poly+" = 0.");
        steps.math(poly+" = 0");
        steps.add("Корни с учётом кратности (численно) — "+join(", ",details)+".");
        List<String> rootMath=new ArrayList<>();
        for(Root r:roots){
            Z z=r.value;
            rootMath.add("λ = "+fmt(z.re)+(z.im==0?"":" ± "+fmt(z.im)+"i")+", s = "+r.count);
        }
        steps.math(join(", ",rootMath));
        steps.add("Для корня λ кратности s берём x^j·exp(λx), 0 ≤ j < s. Для сопряжённой пары используем действительную и мнимую части. Получаем "+n+" независимых функций.");
        steps.math("x^j·exp(λ·x)");
        if(part!=0)steps.add("Первый ненулевой коэффициент имеет индекс "+m+". Частное решение yₚ = ("+fmt(part)+")·"+power("x",m)+". После подстановки остаётся "+fmt(p[m])+"·"+factorial(m)+"·("+fmt(part)+") ≈ "+fmt(p[n+1])+".");
        if(part!=0)steps.math("p(x) = "+multiple(part,m==0?"":power("x",m)));
        steps.add("Две независимые проверки подстановкой. Для каждого корня проверены P(λ), производные с учётом кратности и восстановление всех коэффициентов. "+(exact?"Десятичные значения корней и частного решения также подтверждены точно.":"Десятичные коэффициенты приближённые, поэтому в формуле показан знак ≈."));
        steps.math(exact?"P(λ) = 0":"P(λ) ≈ 0");
        String family=solution(modes,null,"x",m,part,exact);
        if(start==null)return family;
        steps.add("Сдвигаем аргумент на x₀ = "+fmt(X)+". Подставляем начальные значения в решение и его производные, решаем систему для постоянных. Все "+n+" начальных значений проверены обратной подстановкой и независимым валидатором."+(exactCauchy?"":" Коэффициенты задачи Коши показаны приближённо (≈)."));
        return family+"\nПри заданных начальных условиях\n"+solution(modes,c,shifted(X),m,part,exactCauchy);
    }

    static final class SystemRK {
        final E f;
        final Domain domain;
        final int n;
        final double[] signs,temp;
        final double[][] k;
        SystemRK(E f,Domain domain,int n){
            this.f=f;this.domain=domain;this.n=n;
            signs=new double[domain.barriers.size()];
            temp=new double[n+1];k=new double[4][n+1];
        }
        boolean field(double x,double[] u,double[] dest){
            for(int i=0;i<n;i++)if(!(Math.abs(u[i])<=1e8))return false;
            u[n]=f.eval(x,0,0,0,u);
            if(!Double.isFinite(u[n])||!domain.valid(x,u[0],u[1],u[2],signs,u))return false;
            if(dest!=null)System.arraycopy(u,1,dest,0,n);
            return true;
        }
        boolean step(double x,double[] u,double h,double[] out){
            if(!field(x,u,k[0]))return false;
            for(int s=1;s<=3;s++){
                double t=s==3?h:h/2;
                for(int j=0;j<n;j++)temp[j]=u[j]+t*k[s-1][j];
                if(!field(x+t,temp,k[s]))return false;
            }
            for(int j=0;j<n;j++)out[j]=u[j]+h*(k[0][j]+2*k[1][j]+2*k[2][j]+k[3][j])/6;
            return field(x+h,out,null);
        }
        List<double[]> march(double origin,double[] start,double spacing){
            List<double[]> points=new ArrayList<>();
            double[] u=start.clone(),full=new double[n+1],half=full.clone(),fine=full.clone();
            double x=origin;
            int budget=12000;
            for(int j=1;j<=180;j++){
                double target=origin+j*spacing,h=spacing;
                if(target==x)break;
                while((target-x)*spacing>0){
                    if(Math.abs(h)>Math.abs(target-x))h=target-x;
                    if(--budget<0||x+h/2==x||Math.abs(h)<Math.abs(spacing)*1e-10)return points;
                    if(!step(x,u,h,full)||!step(x,u,h/2,half)||!step(x+h/2,half,h/2,fine)){
                        h/=2;continue;
                    }
                    double err=0;
                    for(int i=0;i<n;i++)err=Math.max(err,Math.abs(full[i]-fine[i])/(1+Math.abs(fine[i])));
                    if(err>2e-9){h/=2;continue;}
                    for(int i=0;i<n;i++)u[i]=fine[i]+(fine[i]-full[i])/15;
                    x+=h;
                    if(Math.abs(target-x)<=4*Math.ulp(target)+1e-9*Math.abs(spacing))x=target;
                    if(!field(x,u,null))return points;
                    if(err<1e-10)h*=2;
                }
                points.add(new double[]{target,u[0]});
                x=target;
            }
            return points;
        }
    }
    static String table(double[][] points){
        StringBuilder text=new StringBuilder("Приближённые значения");
        for(int j=0;j<Math.min(5,points.length);j++){
            double[] p=points[j*(points.length-1)/Math.min(4,points.length-1)];
            text.append(String.format(Locale.US,"\ny(%.9g) ≈ %.10g",p[0],p[1]));
        }
        return text.toString();
    }
    static Result evolve(E f,Domain domain,double[] start,double X,double radius,boolean iv,String formula,MathSteps steps){
        int n=start.length-1;
        SystemRK rk=new SystemRK(f,domain,n);
        List<double[]> points=new ArrayList<>();
        if(rk.field(X,start,null)){
            points=rk.march(X,start,-radius/180);
            Collections.reverse(points);
            points.add(new double[]{X,start[0]});
            points.addAll(rk.march(X,start,radius/180));
        }else if(iv)throw invalidStart();
        double[][] pts=points.toArray(new double[0][]);
        if(formula==null&&pts.length<2)throw new IllegalArgumentException("Не удалось сделать устойчивый шаг из начальной точки.");
        List<String> values=new ArrayList<>();
        for(int j=0;j<n;j++)values.add(fmt(start[j]));
        String note=(iv?"Начальные условия":"Пример одного решения")+" при x₀ = "+fmt(X)+", U₀ = ("+join(", ",values)+"). График рассчитан методом RK4.";
        if(pts.length<361)note+=" Расчёт ограничен областью определения, диапазоном или точностью.";
        note+=" Разрывы между узлами могут быть пропущены.";
        steps.add("Для графика объединяем функцию и её производные до порядка "+(n-1)+" в вектор U. Чтобы найти U′, сдвигаем компоненты влево, последней ставим правую часть для "+derivative(n)+".");
        List<String> components=new ArrayList<>();
        for(int j=0;j<n;j++)components.add(derivative(j));
        steps.math("U = ("+join(", ",components)+")");
        steps.add("Начинаем с U("+fmt(X)+") = ("+join(", ",values)+"). Проверяем исходное равенство на стадиях RK4 и сравниваем полный шаг с двумя половинными по всем компонентам.");
        steps.math("U("+fmt(X)+") = ("+join(", ",values)+")");
        if(formula==null)steps.add("Аналитическая формула не подтверждена. Итог — численные значения функции на графике и в таблице.");
        if(formula==null)steps.numeric(pts);else{
            int last=Math.max(formula.lastIndexOf("y(x) = "),formula.lastIndexOf("y(x) ≈ "));
            steps.finish(formula.substring(last));
        }
        return new Result((formula==null?"Численное решение (RK4)":"Линейное ОДУ")+" "+n+"-го порядка",formula==null?table(pts):formula,steps,pts,note);
    }

    static String join(String sep,Collection<String> items){
        StringBuilder text=new StringBuilder();
        for(String item:items){
            if(text.length()>0)text.append(sep);
            text.append(item);
        }
        return text.toString();
    }
    static String approx(double x){
        return fmt(BigDecimal.valueOf(x).round(new java.math.MathContext(9)).doubleValue());
    }
    // Only expressions emitted by the solver enter the formatter, never prose or raw input.
    static final class MathSteps extends ArrayList<String> {
        private static final long serialVersionUID=1;
        final List<String> formulas=new ArrayList<>();
        String type="explicit",result="";
        @Override public boolean add(String text){formulas.add("");return super.add(text);}
        void math(String expr){formulas.set(size()-1,tex(expr));}
        void finish(String expr){result=tex(expr);}
        void numeric(double[][] p){
            type="numeric";
            List<String> rows=new ArrayList<>();
            for(int j=0;j<Math.min(5,p.length);j++){
                double[] pair=p[j*(p.length-1)/Math.min(4,p.length-1)];
                rows.add("y("+tex(approx(pair[0]))+")\\approx "+tex(approx(pair[1])));
            }
            result=join("\\qquad ",rows);
        }
    }
    static int closing(String s,int j){
        int depth=0;
        for(int i=j;i<s.length();i++){
            char c=s.charAt(i);
            if(c=='('||c=='[')depth++;
            if((c==')'||c==']')&&--depth==0)return i;
        }
        throw new IllegalArgumentException("Незакрытые скобки в формуле");
    }
    static String tex(String s){
        s=s.trim();
        // Split top-level relations and sums before formatting a quotient.
        int last=0,slash=-1;
        StringBuilder out=new StringBuilder();
        for(int j=0;j<s.length();j++){
            char c=s.charAt(j);
            if(c=='('||c=='['){j=closing(s,j);continue;}
            if(c=='/')slash=j;
            if(c=='='||c=='+'||c=='−'||c=='±'||c=='≈'||c=='≠'||c=='≤'){
                if(j==last)continue;
                out.append(tex(s.substring(last,j))).append(c=='±'?"\\pm ":c=='≈'?"\\approx ":c=='≠'?"\\ne ":c=='≤'?"\\le ":c=='−'?"-":String.valueOf(c));
                last=j+1;
            }
        }
        if(last>0)return out.append(tex(s.substring(last))).toString();
        if(slash>=0)return "\\frac{"+tex(s.substring(0,slash))+"}{"+tex(s.substring(slash+1))+"}";
        for(int j=0;j<s.length();j++){
            char c=s.charAt(j);
            if(c=='('||c=='['){
                int end=closing(s,j);
                out.append(c=='('?"\\left(":"\\left[").append(tex(s.substring(j+1,end))).append(c=='('? "\\right)":"\\right]");
                j=end;continue;
            }
            if(c=='∫'){
                out.append("\\int ");
                if(j+1<s.length()&&s.charAt(j+1)=='['){
                    int end=closing(s,j+1);
                    String body=s.substring(j+2,end);
                    int comma=body.indexOf(',');
                    if(comma>=0){
                        out.append("_{").append(tex(body.substring(0,comma))).append("}^{").append(tex(body.substring(comma+1))).append("}");
                        j=end;
                    }
                }
                continue;
            }
            if(c=='^'&&j+1<s.length()){
                if(s.charAt(j+1)=='('){
                    int end=closing(s,j+1);
                    String value=s.substring(j+2,end);
                    out.append("^{").append(tex(value)).append("}");
                    j=end;
                }else out.append("^{").append(s.charAt(++j)).append("}");
                continue;
            }
            if(c=='C'&&j+1<s.length()&&Character.isDigit(s.charAt(j+1))){
                out.append("C_{").append(s.charAt(++j)).append("}");continue;
            }
            if(c=='e'&&j>0&&Character.isDigit(s.charAt(j-1))&&j+1<s.length()&&
                 (s.charAt(j+1)=='-'||Character.isDigit(s.charAt(j+1)))){
                int k=j+1;if(s.charAt(k)=='-')k++;
                while(k<s.length()&&Character.isDigit(s.charAt(k)))k++;
                out.append("\\times 10^{").append(s,j+1,k).append("}");j=k-1;continue;
            }
            if(s.startsWith("sqrt(",j)||s.startsWith("abs(",j)){
                boolean sqrt=s.startsWith("sqrt(",j);
                int start=j+(sqrt?4:3),end=closing(s,start);
                out.append(sqrt?"\\sqrt{":"\\left|").append(tex(s.substring(start+1,end))).append(sqrt?"}":"\\right|");
                j=end;continue;
            }
            if(s.startsWith("sin",j)||s.startsWith("cos",j)||s.startsWith("tan",j)||s.startsWith("exp",j)){
                out.append("\\").append(s,j,j+3).append(" ");j+=2;continue;
            }
            if(s.startsWith("sgn",j)){out.append("\\mathrm{sgn}");j+=2;continue;}
            if(s.startsWith("ln",j)){out.append("\\ln ");j++;continue;}
            if(c==' '&&j+2<s.length()&&s.charAt(j+1)=='d'&&"xyt".indexOf(s.charAt(j+2))>=0){
                out.append("\\,\\mathrm{d}").append(s.charAt(j+2));j+=2;continue;
            }
            switch(c){
                case '⁽':out.append("^{(");break;
                case '⁾':out.append(")}");break;
                case '±':out.append("\\pm ");break;
                case '·':out.append("\\cdot ");break;
                case '′':out.append("'");break;
                case '″':out.append("''");break;
                case '²':out.append("^{2}");break;
                case 'μ':out.append("\\mu ");break;
                case 'λ':out.append("\\lambda ");break;
                case '₁':out.append("_{1}");break;
                case '₂':out.append("_{2}");break;
                case '₃':out.append("_{3}");break;
                case '₄':out.append("_{4}");break;
                case '−':out.append("-");break;
                case ' ':break;
                default:out.append(c);
            }
        }
        return out.toString();
    }

    static IllegalArgumentException invalidStart(){
        return new IllegalArgumentException("Начальная точка вне области определения, коэффициент при производной равен нулю или подстановка не подтверждается.");
    }
    static double[][] graph(E F,Domain domain,double x,double y,double d,double radius,boolean second){
        double[] signs=new double[domain.barriers.size()];
        double f=F.eval(x,y,d,0);
        if(!domain.valid(x,y,second?d:f,second?f:0,signs))return new double[0][];
        List<double[]> all=direction(F,domain,signs,x,y,d,-radius/180,second);
        Collections.reverse(all);
        all.add(new double[]{x,y});
        all.addAll(direction(F,domain,signs,x,y,d,radius/180,second));
        return all.toArray(new double[0][]);
    }
    static double slope(E F,Domain domain,double[] signs,double x,double y,double d,boolean second){
        double f=F.eval(x,y,d,0);
        return domain.valid(x,y,second?d:f,second?f:0,signs)?f:Double.NaN;
    }
    static boolean step(E F,Domain domain,double[] signs,double x,double y,double d,double h,boolean second,double[] out){
        double f1=slope(F,domain,signs,x,y,d,second),k1=second?d:f1;
        double d2=second?d+h*f1/2:0;
        double f2=slope(F,domain,signs,x+h/2,y+h*k1/2,d2,second),k2=second?d2:f2;
        double d3=second?d+h*f2/2:0;
        double f3=slope(F,domain,signs,x+h/2,y+h*k2/2,d3,second),k3=second?d3:f3;
        double d4=second?d+h*f3:0;
        double f4=slope(F,domain,signs,x+h,y+h*k3,d4,second),k4=second?d4:f4;
        out[0]=y+h*(k1+2*k2+2*k3+k4)/6;
        out[1]=second?d+h*(f1+2*f2+2*f3+f4)/6:0;
        return Math.abs(out[0])<=1e8&&Math.abs(out[1])<=1e8&&
            Double.isFinite(slope(F,domain,signs,x+h,out[0],out[1],second));
    }
    static List<double[]> direction(E F,Domain domain,double[] signs,double start,double y,double d,double spacing,boolean second){
        List<double[]> points=new ArrayList<>();
        double[] full=new double[2],half=new double[2],fine=new double[2];
        double x=start,h=spacing;
        int budget=12000;
        for(int j=1;j<=180;j++){
            double target=start+j*spacing;
            if(target==x)break;
            while((target-x)*spacing>0){
                if(Math.abs(h)>Math.abs(target-x))h=target-x;
                if(--budget<0||x+h/2==x||Math.abs(h)<Math.abs(spacing)*1e-10)return points;
                if(!step(F,domain,signs,x,y,d,h,second,full)||
                   !step(F,domain,signs,x,y,d,h/2,second,half)||
                   !step(F,domain,signs,x+h/2,half[0],half[1],h/2,second,fine)){
                    h/=2;
                    continue;
                }
                double err=0;
                for(int k=0;k<2;k++)err=Math.max(err,Math.abs(fine[k]-full[k])/(1+Math.abs(fine[k])));
                if(err>2e-9){h/=2;continue;}
                y=fine[0]+(fine[0]-full[0])/15;
                d=fine[1]+(fine[1]-full[1])/15;
                x+=h;
                if(Math.abs(target-x)<=4*Math.ulp(target)+1e-9*Math.abs(spacing))x=target;
                if(!Double.isFinite(slope(F,domain,signs,x,y,d,second)))return points;
                if(err<1e-10)h*=2;
            }
            points.add(new double[]{target,y});
            x=target;
            h=spacing;
        }
        return points;
    }
    static String graphNote(double[][] p,boolean initial,double X,double Y,double D,boolean second){
        if(p.length==0)return "Для примера задайте начальную точку в области определения.";
        String note=(initial?"Численный график для ваших условий":"Пример одного решения")+" при x₀="+fmt(X)+", y₀="+fmt(Y)+(second?", y′₀="+fmt(D):"")+". Метод RK4 с контролем шага. Подстановка в исходное ОДУ проверяется на этапах расчёта.";
        if(p.length<361)note+=" График ограничен областью определения, диапазоном чисел или точностью.";
        return note+" Отдельные разрывы могут быть пропущены.";
    }
}
