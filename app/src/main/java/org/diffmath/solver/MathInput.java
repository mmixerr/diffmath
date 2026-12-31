package org.diffmath.solver;

import java.util.regex.*;

final class MathInput {
    private static final Pattern LEIBNIZ=Pattern.compile("\\\\(?:d|t)?frac\\{d(?:\\^\\{?([1-8])\\}?)?y\\}\\{dx(?:\\^\\{?([1-8])\\}?)?\\}");
    static String convert(String tex){
        if(tex.length()>2048)throw new IllegalArgumentException();
        String s=tex.replaceAll("\\s+","").replace("\\left","").replace("\\right","")
            .replace("\\,","").replace("\\!","").replace("\\;","").replace("\\quad","")
            .replace("\\cdot","*").replace("\\times","*").replace("\\div","/")
            .replace("\\prime","'").replace("′","'").replace("″","''")
            .replace("−","-").replace("\\pi","pi").replace("\\mathrm{d}","d")
            .replaceAll("\\\\(?:mathrm|mathit|mathbf)\\{([dxy])\\}","$1")
            .replaceAll("\\\\(sin|cos|tan|ln|exp|log)","$1")
            .replaceAll("\\^\\{('+)}","$1").replace("^'","'")
            .replaceAll("y\\^\\{\\(([1-8])\\)\\}","y^($1)")
            .replaceAll("y('+|\\^\\([1-8]\\))\\(x\\)","y$1").replace("y(x)","y");
        Matcher m=LEIBNIZ.matcher(s);StringBuffer out=new StringBuffer();
        while(m.find()){
            String a=m.group(1),b=m.group(2);
            if(!java.util.Objects.equals(a,b))throw new IllegalArgumentException();
            m.appendReplacement(out,a==null?"y'":"y^("+a+")");
        }
        m.appendTail(out);
        MathInput parser=new MathInput(out.toString());
        String result=parser.expression(0);
        if(!result.matches("[0-9a-z+*/^=().,'-]+")||result.length()>400)throw new IllegalArgumentException();
        return result;
    }
    private final String s;
    private int pos;
    private MathInput(String value){s=value;}
    private String group(int level){
        if(pos>=s.length()||s.charAt(pos++)!='{')throw new IllegalArgumentException();
        return expression(level+1);
    }
    private String expression(int level){
        if(level>24)throw new IllegalArgumentException();
        StringBuilder out=new StringBuilder();
        while(pos<s.length()){
            if(s.startsWith("\\frac",pos)||s.startsWith("\\dfrac",pos)||s.startsWith("\\tfrac",pos)){
                pos+=s.startsWith("\\frac",pos)?5:6;
                String num=group(level),den=group(level);
                out.append("((").append(num).append(")/(").append(den).append("))");
            }else if(s.startsWith("\\sqrt",pos)){
                pos+=5;out.append("sqrt(").append(group(level)).append(")");
            }else if(s.startsWith("^{",pos)){
                pos++;String exponent=group(level);
                // y^(n) is reserved for derivatives. Ordinary powers use y^n.
                out.append("^").append(exponent.matches("[0-9]+")?exponent:"("+exponent+")");
            }else if(s.charAt(pos)=='{'){
                out.append("(").append(group(level)).append(")");
            }else{
                char c=s.charAt(pos++);
                if(c=='}'){
                    if(level==0||out.length()==0)throw new IllegalArgumentException();
                    return out.toString();
                }
                out.append(c);
            }
        }
        if(level>0)throw new IllegalArgumentException();
        return out.toString();
    }
}
