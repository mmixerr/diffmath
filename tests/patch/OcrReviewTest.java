package org.diffmath.solver.patch;
public final class OcrReviewTest {
    static int checks=0;
    static void ck(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    static OcrReview.Result good(String raw,int order,String expected){
        OcrReview.Result r=OcrReview.review(raw);
        ck(r.valid,"Expected success for "+raw+"; "+r.error);
        ck(r.order==order,"Order "+raw+" -> "+r.order);
        ck(r.requiresConfirmation,"Confirm always");
        if(expected!=null)ck(expected.equals(r.canonical),"Canon "+raw+" -> "+r.canonical+" vs "+expected);
        ck(r.latex!=null&&!r.latex.isEmpty(),"Safe LaTex");
        return r;
    }
    static void bad(String s){OcrReview.Result r=OcrReview.review(s);ck(!r.valid&&r.canonical==null&&r.error!=null,"Invalid should fail closed "+s+" -> "+r.canonical);}
    static void mainExamples(){
        good(" y' = x*y ",1,"y'=(x*y)");
        good("y′=x·y",1,"y'=(x*y)");
        good("y″+y=0",2,"(y^(2)+y)=0");
        good("y‴=6",3,"y^(3)=6");
        good("y''''''''=0",8,"y^(8)=0");
        good("y^{(3)}=y^3",3,"y^(3)=(y^3)");
        good("y⁽⁴⁾+y²=0",4,"(y^(4)+(y^2))=0");
        good("y^{\\prime\\prime}+y^{3}=0",2,"(y^(2)+(y^3))=0");
        good("$$\\frac{d^2 y}{d x^2}+2\\frac{dy}{dx}+y=0$$",2,"((y^(2)+(2*y'))+y)=0");
        good("\\frac{\\mathrm{d}^{8}y}{\\mathrm{d}x^{8}}=40320",8,"y^(8)=40320");
        good("d³y/dx³=6",3,"y^(3)=6");
        good("dy/dx=\\frac{x+1}{2y}",1,"y'=((x+1)/(2*y))");
        good("y'=\\frac{\\frac{x}{2}}{\\frac{y}{3}}",1,"y'=((x/2)/(y/3))");
        good("y'=(y)^(3)",1,"y'=(y^3)");
        good("y'=\\frac{1}{y^2}",1,"y'=(1/(y^2))");
        good("y'=\\sin\\left(x+y\\right)",1,"y'=sin((x+y))");
        good("y'=\\sqrt{x^2+y^2}",1,null);
        good("y'=\\left|x-y\\right|",1,"y'=abs((x-y))");
        good("y'=xy+2x",1,"y'=((x*y)+(2*x))");
        good("y'=−x−y",1,"y'=((-x)-y)");
        good("y'=2,5*y",1,"y'=(2.5*y)");
        good("y'=х*у",1,"y'=(x*y)");
        good("y'=\\pi*x+e",1,"y'=((pi*x)+e)");
        good("\\(y'=x\\)",1,"y'=x");
        good("\\[y'=x\\]",1,"y'=x");
        good("y'=\\frac{1}{1+x^2}",1,null);
        good("y'=2e^x",1,null);
        good("y'=x^-2",1,null);
        good("y'=y⁻²",1,null);
        ck(!good("y”=y",2,"y^(2)=y").notes.isEmpty(),"Quote warning");
        ck(!good("y^(4)=0",4,"y^(4)=0").notes.isEmpty(),"Derivative/product warning");
        ck(!good("dy/dx=2*y",1,"y'=(2*y)").notes.isEmpty(),"Leibniz warning");
        ck(!good("y'=\\sin x y",1,"y'=(sin(x)*y)").notes.isEmpty(),"Function shorthand warning");
        ck(!good("y' = 0,25y",1,"y'=(0.25*y)").notes.isEmpty(),"Comma warning");
        ck(!good("y'(x)=y(x)",1,"y'=y").notes.isEmpty(),"Dependent argument reviewed");
        ck(!good("y'=1/2y",1,"y'=((1/2)*y)").notes.isEmpty(),"Implicit multiplication after division reviewed");
        ck(OcrReview.compare("y′=xy","y'=x*y").agreement,"Consensus");
        ck(!OcrReview.compare("y'=x","y''=x").agreement,"Do not select between derivative counts");
        ck(!OcrReview.compare("y'=x/y","y'=xy").agreement,"Do not choose missing slash");
        ck(!OcrReview.compare("y'=O","y'=0").agreement,"Do not repair ambiguous symbols");
    }
    static void invalidExamples(){
        for(String s:new String[]{
            "y=x","y'''''","y'+x=y=0","y'''''''''=0","y^(9)=0","y^(0)=0",
            "\\frac{d^2y}{dx^3}=0","d^2y/dx=0","dy/dx^2=0","\\frac{dy}{dt}=0",
            "y'=\\frac{x}","y'=\\frac{x}{", "y'=\\frac{dy}{dx+1}",
            "y'=O+y","y'=l+y","y'=I+y","y'=log(x)","y'=\\log(x)",
            "y'=x_1","y'=\\partial x","y'=\\sqrt[3]{x}","y'=\\input{/etc/passwd}",
            "y'=\\href{evil}{x}","y'=\\text{run code}","y'=\\mathrm{t}",
            "y'=x)", "y'=x^", "y'=(x+y","y'=1.2.3","y'=1,",
            "y'=1e-3","y'=1e3","y'=x2","y'=y2","y'=y(2)","y'=1 2","y'=sinx^2","y'=x\\right","y'=x;z=0","y'=y'''''\\", 
            "y'=y'''x'''","y'=y^{(999999999999999999999999999999)}",
            "y'=|x","y'=???","y'=", "=y'","y'! = x","",null
        })bad(s);
        StringBuilder n=new StringBuilder("y'=");for(int i=0;i<100;i++)n.append("(");n.append("x");for(int i=0;i<100;i++)n.append(")");bad(n.toString());
    }
    static void randomized(){
        java.util.Random rand=new java.util.Random(8484);
        for(int i=0;i<100;i++){
            int k=1+rand.nextInt(8),a=1+rand.nextInt(9),b=1+rand.nextInt(9);
            String d=k==1?"y'":"y^("+k+")";
            String expected="("+d+"+("+a+"*y))="+b;
            OcrReview.Result x=good(d+"+"+a+" y="+b,k,expected);
            OcrReview.Result y=good("\\frac{d^{"+k+"} y}{d x^{"+k+"}}+"+a+"\\cdot y="+b,k,expected);
            ck(x.canonical.equals(y.canonical),"Derivative notation agreement");
            ck(x.canonical.equals(OcrReview.review(x.canonical).canonical),"Canonical idempotence");
        }
    }
    static void fuzz(){
        java.util.Random rand=new java.util.Random(4492);String symbols="xy0123^'()+-*/=|d., {}[]";
        for(int i=0;i<2000;i++){StringBuilder s=new StringBuilder("y'=");for(int j=0;j<1+rand.nextInt(30);j++)s.append(symbols.charAt(rand.nextInt(symbols.length())));
            OcrReview.Result r=OcrReview.review(s.toString());ck(r.requiresConfirmation,"Confirm on malformed input");
            if(r.valid){OcrReview.Result repeat=OcrReview.review(r.canonical);ck(repeat.valid,"Canonical reparses "+r.canonical);ck(repeat.canonical.equals(r.canonical),"Canon stable "+r.canonical+" vs "+repeat.canonical);}
        }
    }
    public static void main(String[] args){mainExamples();invalidExamples();randomized();fuzz();System.out.println("OCR REVIEW: "+checks+" checks passed");}
}

