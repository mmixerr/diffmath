package org.diffmath.solver.patch;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Pure Java 8. Converts restricted math OCR / LaTeX to DiffMath's documented syntax.
 * This is a review gate, never a solver or a confidence model.
 * All successful OCR candidates still require human confirmation against the original crop.
 */
public final class OcrReview {
    private OcrReview() {}
    public static final int MAX_RAW = 1800, MAX_CANONICAL = 400, MAX_ORDER = 8;
    public static final class Result {
        public final String raw, canonical, latex, error;
        public final List<String> notes;
        public final int order;
        public final boolean valid, requiresConfirmation;
        private Result(String raw, String canonical, String latex, int order, List<String> notes, String error) {
            this.raw = raw; this.canonical = canonical; this.latex = latex; this.order = order;
            this.notes = Collections.unmodifiableList(new ArrayList<String>(notes)); this.error = error;
            this.valid = error == null; this.requiresConfirmation = true;
        }
    }

    /** Compare outputs of two recognition passes. Never chooses a winning formula. */
    public static final class Comparison {
        public final Result first, second;
        public final boolean agreement;
        public final String message;
        private Comparison(Result a, Result b) {
            first=a; second=b;
            agreement=a.valid && b.valid && a.canonical.equals(b.canonical);
            message=agreement ? "Обе записи совпали после нормализации. Сверьте с исходным снимком."
                    : "Распознавания различаются или не прошли проверку. Выберите/исправьте только после сверки со снимком.";
        }
    }
    public static Comparison compare(String first, String second) {
        return new Comparison(review(first), review(second));
    }
    /** Formula-model output has whitespace between individual decimal digit tokens. */
    public static Result reviewModel(String raw) {
        if(raw==null || raw.length()>MAX_RAW) return review(raw);
        String styled=unwrapModelStyles(raw,0);
        // Seen on real MathWriting: y^{\prime\prime} was decoded as y^{1 1}.
        // In a mixed-order equation the other derivative could make the whole expression
        // parse as a valid but different ODE. Never coerce an ambiguous 1-token sequence.
        if(java.util.regex.Pattern.compile("(?<![A-Za-z])y\\s*\\^\\s*\\{\\s*1(?:\\s+1){0,7}\\s*\\}").matcher(styled).find()){
            return bad(raw, Collections.singletonList("Распознана цифра 1 (или несколько) в степени y; модель может путать цифры со штрихами производной."),
                    "Проверьте степень y или число штрихов по фото. Запишите вручную y^1 или y^11 для степени, y' или y'' для производной.");
        }
        String joined=styled.replaceAll("(?<=[0-9])\\s+(?=[0-9])", "")
                .replaceAll("(?<=[0-9])\\s*([.,])\\s*(?=[0-9])", "$1");
        Result r=review(joined);
        if(raw.equals(joined)) return r;
        List<String> notes=new ArrayList<String>(r.notes);
        if(!styled.equals(raw))notes.add("Убраны команды начертания модели, математические скобки и знаки сохранены.");
        if(!joined.equals(styled))notes.add("Модель разделила цифры пробелами: сверены ли разряды и десятичный знак с фото?");
        return new Result(raw,r.canonical,r.latex,r.order,notes,r.error);
    }
    // UniMERNet may generate a font wrapper around an entire equation (including primes,
    // fractions, or nested braces). These commands change typeface, not math semantics.
    // Only the three specific math-font commands are unwrapped; \text and all unknown
    // commands still go through the restricted lexer. Any input still needs confirmation.
    private static String unwrapModelStyles(String raw,int depth) {
        if(depth>=16)return raw;
        StringBuilder out=new StringBuilder();
        for(int i=0;i<raw.length();){
            String command=null;
            if(raw.startsWith("\\mathrm",i))command="\\mathrm";
            else if(raw.startsWith("\\mathit",i))command="\\mathit";
            else if(raw.startsWith("\\mathbf",i))command="\\mathbf";
            if(command!=null){
                int p=skipWs(raw,i+command.length());
                if(p<raw.length()&&raw.charAt(p)=='{'){
                    int level=1,j=p+1;
                    for(;j<raw.length()&&level>0;j++){
                        char c=raw.charAt(j);
                        if(c=='{')level++;
                        else if(c=='}')level--;
                    }
                    if(level==0){
                        out.append(' ').append(unwrapModelStyles(raw.substring(p+1,j-1),depth+1)).append(' ');
                        i=j;continue;
                    }
                }
            }
            out.append(raw.charAt(i++));
        }
        return out.toString();
    }
    public static Comparison compareReviewed(Result a, Result b) {
        return new Comparison(a,b);
    }
    public static Result review(String raw) {
        List<String> notes=new ArrayList<String>();
        if(raw == null || raw.trim().isEmpty()) return bad(raw, notes, "Формула пуста.");
        if(raw.length() > MAX_RAW) return bad(raw, notes, "Слишком длинная запись OCR.");
        try {
            Parser p=new Parser(lex(raw, notes), notes);
            Node left=p.add(); p.expect("=");
            Node right=p.add(); p.expect("EOF");
            int order=Math.max(left.order, right.order);
            if(order==0) throw fail("В уравнении нет распознанной производной y. Проверьте штрихи.");
            String c=left.canonical()+"="+right.canonical();
            if(c.length()>MAX_CANONICAL) throw fail("После нормализации длиннее 400 символов. Сократите запись вручную.");
            return new Result(raw,c,left.latex()+"="+right.latex(),order,notes,null);
        } catch(ParseFailure e) {
            return bad(raw,notes,e.getMessage());
        }
    }
    private static Result bad(String raw, List<String> notes, String error) {
        return new Result(raw,null,null,0,notes,error);
    }
    private static final class ParseFailure extends RuntimeException { ParseFailure(String m){super(m);} }
    private static ParseFailure fail(String m){return new ParseFailure(m);}
    private static void note(List<String> notes,String s){if(!notes.contains(s))notes.add(s);}
    private static final class Token {
        final String kind, value;
        final int pos;
        Token(String k, String v, int p){kind=k;value=v;pos=p;}
        boolean is(String k){return kind.equals(k);}
    }
    private static Token token(String k,int p){return new Token(k,k,p);}
    private static final String[] FUNCTIONS={"sqrt","sin","cos","tan","exp","ln","abs"};
    private static boolean isFn(String s){for(String f:FUNCTIONS)if(f.equals(s))return true;return false;}
    private static boolean asciiDigit(char ch){return ch>='0'&&ch<='9';}
    private static boolean asciiLetter(char ch){return ch>='a'&&ch<='z'||ch>='A'&&ch<='Z';}
    private static int superscript(char ch){return "⁰¹²³⁴⁵⁶⁷⁸⁹".indexOf(ch);}
    private static int skipWs(String s,int x){while(x<s.length()&&Character.isWhitespace(s.charAt(x)))x++;return x;}
    private static void appendPrime(List<Token> out,int n,int p){for(int j=0;j<n;j++)out.add(token("'",p));}
    private static List<Token> lex(String raw,List<String> notes) {
        // Only recognized presentation wrappers are accepted; never strip arbitrary commands.
        String s=raw.trim();
        if(s.startsWith("$$")&&s.endsWith("$$")&&s.length()>4)s=s.substring(2,s.length()-2);
        else if(s.startsWith("$")&&s.endsWith("$")&&s.length()>2)s=s.substring(1,s.length()-1);
        else if(s.startsWith("\\(")&&s.endsWith("\\)")||s.startsWith("\\[")&&s.endsWith("\\]"))s=s.substring(2,s.length()-2);
        List<Token> out=new ArrayList<Token>();
        int i=0;
        while(i<s.length()){
            int pos=i;char ch=s.charAt(i++);
            if(Character.isWhitespace(ch)||ch=='~')continue;
            if(ch=='\\'){
                if(i==s.length())throw fail("Незавершённая команда LaTeX.");
                char c=s.charAt(i);
                if(c==','||c==';'||c=='!'||c==':'||c==' '){i++;continue;}
                int start=i;
                while(i<s.length()&&asciiLetter(s.charAt(i)))i++;
                if(start==i)throw fail("Неподдерживаемая команда LaTeX около позиции "+(pos+1)+".");
                String cmd=s.substring(start,i);
                if(cmd.equals("left")||cmd.equals("right")||cmd.equals("bigl")||cmd.equals("bigr")||cmd.equals("Bigl")||cmd.equals("Bigr")){
                    i=skipWs(s,i); if(i==s.length()||"()[]|".indexOf(s.charAt(i))<0)throw fail("После \\"+cmd+" ожидается скобка.");
                    continue;
                }
                if(cmd.equals("quad")||cmd.equals("qquad"))continue;
                if(cmd.equals("displaystyle")&&out.isEmpty())continue;
                if(cmd.equals("frac")||cmd.equals("dfrac")||cmd.equals("tfrac")){out.add(token("FRAC",pos));continue;}
                if(cmd.equals("cdot")||cmd.equals("times")){out.add(token("*",pos));continue;}
                if(cmd.equals("div")){out.add(token("/",pos));continue;}
                if(cmd.equals("prime")){out.add(token("'",pos));continue;}
                if(cmd.equals("pi")){out.add(new Token("C","pi",pos));continue;}
                if(cmd.equals("log"))throw fail("Уточните основание log. Для натурального логарифма используйте ln.");
                if(cmd.equals("mathrm")||cmd.equals("mathit")||cmd.equals("mathbf")||cmd.equals("text")){
                    int j=skipWs(s,i);
                    if(j>=s.length()||s.charAt(j)!='{')throw fail("Ожидается {d} в команде дифференциала.");
                    int k=s.indexOf('}',j+1);
                    if(k<0)throw fail("Незакрытая команда оформления.");
                    String styled=s.substring(j+1,k).trim();
                    if(styled.equals("d"))out.add(token("D",pos));
                    else if(!cmd.equals("text")&&(styled.equals("x")||styled.equals("y")))out.add(token(styled,pos));
                    else throw fail("В оформлении допускается только одиночная переменная x/y/d.");
                    i=k+1;continue;
                }
                if(isFn(cmd)){if(cmd.equals("sqrt")&&skipWs(s,i)<s.length()&&s.charAt(skipWs(s,i))=='[')throw fail("Корень с показателем пока не поддержан. Введите степень явно.");out.add(new Token("F",cmd,pos));continue;}
                throw fail("Неподдерживаемая команда LaTeX: \\"+cmd+". Не распознаём её как другой знак.");
            }
            if(ch=='−'||ch=='–'||ch=='—'){out.add(token("-",pos)); if(ch!='−')note(notes,"Типографское тире прочитано как минус: сверьте знак."); continue;}
            if(ch=='×'||ch=='·'||ch=='⋅'){out.add(token("*",pos));continue;}
            if(ch=='÷'||ch=='⁄'){out.add(token("/",pos));continue;}
            if(ch=='′'||ch=='’'||ch=='‘'||ch=='´'||ch=='\u02B9'){
                appendPrime(out,1,pos);
                if(ch!='′')note(notes,"Штрихоподобный знак принят за производную. Сверьте его число и положение.");
                continue;
            }
            if(ch=='″'||ch=='‴'||ch=='⁗'){appendPrime(out,ch=='″'?2:ch=='‴'?3:4,pos);continue;}
            if(ch=='"'||ch=='”'||ch=='“'){
                appendPrime(out,2,pos);note(notes,"Кавычки предложены как два штриха. Подтвердите порядок производной или исправьте.");continue;
            }
            if(superscript(ch)>=0||ch=='⁻'||ch=='⁺'||ch=='⁽'){
                out.add(token("^",pos));out.add(token("{",pos));
                if(ch=='⁽'){
                    out.add(token("(",pos));
                    while(i<s.length()&&superscript(s.charAt(i))>=0){
                        // Sequence parsed below as one number.
                        int k=i;StringBuilder n=new StringBuilder();while(i<s.length()&&superscript(s.charAt(i))>=0)n.append(superscript(s.charAt(i++)));
                        out.add(new Token("N",n.toString(),k));
                    }
                    if(i>=s.length()||s.charAt(i++)!='⁾')throw fail("Незакрытые надстрочные скобки.");
                    out.add(token(")",pos));out.add(token("}",pos));continue;
                }
                if(ch=='⁻'||ch=='⁺')out.add(token(ch=='⁻'?"-":"+",pos));else i--;
                StringBuilder n=new StringBuilder();
                while(i<s.length()&&superscript(s.charAt(i))>=0)n.append(superscript(s.charAt(i++)));
                if(n.length()==0)throw fail("Неясный надстрочный показатель.");
                out.add(new Token("N",n.toString(),pos));out.add(token("}",pos));continue;
            }
            if(ch=='π'||ch=='ℯ'){out.add(new Token("C",ch=='π'?"pi":"e",pos));continue;}
            if(ch=='√'){if(skipWs(s,i)<s.length()&&s.charAt(skipWs(s,i))=='[')throw fail("Уточните показатель корня.");out.add(new Token("F","sqrt",pos)); continue;}
            if(ch=='х'||ch=='у'||ch=='Х'||ch=='У'){
                out.add(token(ch=='х'||ch=='Х'?"x":"y",pos));
                note(notes,"Кириллические х/у приведены к латинским x/y. Сверьте переменные.");
                continue;
            }
            if(ch=='['||ch==']'){out.add(token(ch=='['?"(":")",pos));continue;}
            if("+-*/^=(){}|'".indexOf(ch)>=0){out.add(token(String.valueOf(ch),pos));continue;}
            if(asciiDigit(ch)||ch=='.'||ch==','){
                int start=pos;i=pos;StringBuilder n=new StringBuilder();boolean decimal=false, digit=false;
                while(i<s.length()){
                    char c=s.charAt(i);
                    if(asciiDigit(c)){n.append(c);digit=true;i++;continue;}
                    if(c=='.'||c==','){
                        if(decimal)throw fail("В числе несколько десятичных разделителей.");
                        if(c==','&&(i==start||i+1>=s.length()||!asciiDigit(s.charAt(i-1))||!asciiDigit(s.charAt(i+1))))throw fail("Запятая вне десятичного числа.");
                        if(c==',')note(notes,"Десятичная запятая приведена к точке. Сверьте число.");
                        decimal=true;n.append('.');i++;continue;
                    }break;
                }
                if(!digit)throw fail("Не распознано число около позиции "+(start+1)+".");
                if(n.charAt(0)=='.')n.insert(0,'0');if(n.charAt(n.length()-1)=='.')n.append('0');
                if(n.length()>32)throw fail("Слишком длинное число.");
                try{if(!Double.isFinite(Double.parseDouble(n.toString())))throw fail("Недопустимое число.");}catch(NumberFormatException e){throw fail("Некорректное число.");}
                out.add(new Token("N",n.toString(),start));
                if(i+1<s.length()&&(s.charAt(i)=='e'||s.charAt(i)=='E')&&
                   (asciiDigit(s.charAt(i+1))||((s.charAt(i+1)=='+'||s.charAt(i+1)=='-')&&i+2<s.length()&&asciiDigit(s.charAt(i+2))))){
                    throw fail("Неоднозначная запись с e, например 1e-3. Уточните 10^(-3) или выражение с e.");
                }
                continue;
            }
            boolean found=false;
            for(String fn:FUNCTIONS)if(s.startsWith(fn,pos)){
                i=pos+fn.length();if(fn.equals("sqrt")&&skipWs(s,i)<s.length()&&s.charAt(skipWs(s,i))=='[')throw fail("Уточните показатель корня.");out.add(new Token("F",fn,pos));found=true;break;
            }
            if(found)continue;
            if(s.startsWith("log",pos))throw fail("Уточните основание log; используйте ln для натурального логарифма.");
            if(s.startsWith("pi",pos)){out.add(new Token("C","pi",pos));i=pos+2;continue;}
            if(ch=='e'){out.add(new Token("C","e",pos));continue;}
            if(ch=='x'||ch=='y'){out.add(token(String.valueOf(ch),pos));continue;}
            if(ch=='d'){out.add(token("D",pos));continue;}
            if(ch=='X'||ch=='Y'){
                out.add(token(String.valueOf(Character.toLowerCase(ch)),pos));
                note(notes,"Заглавные X/Y приведены к x/y; проверьте регистр и переменные.");continue;
            }
            if(ch=='O'||ch=='I'||ch=='l'||ch=='o')throw fail("Неоднозначный символ «"+ch+"». Проверьте, не перепутаны ли цифры 0/1 или буквы.");
            throw fail("Нераспознанный символ «"+ch+"» около позиции "+(pos+1)+".");
        }
        if(out.size()>450)throw fail("Слишком много элементов записи.");
        out.add(token("EOF",s.length()));
        return out;
    }

    private static final class Node {
        final String kind, value; final Node a,b; final int order;
        Node(String k,String v,Node a,Node b,int order) {
            kind=k;value=v;this.a=a;this.b=b;
            this.order=Math.max(order,Math.max(a==null?0:a.order,b==null?0:b.order));
        }
        static Node atom(String k,String v){return new Node(k,v,null,null,0);}
        static Node deriv(int n){return new Node("D",Integer.toString(n),null,null,n);}
        static Node unary(String k,String v,Node x){return new Node(k,v,x,null,0);}
        static Node binary(String k,Node a,Node b){return new Node(k,k,a,b,0);}
        String canonical(){
            switch(kind){
                case "N":case "V":case "C":return value;
                case "D":int n=Integer.parseInt(value);return n==1?"y'":"y^("+n+")";
                case "F":return value+"("+a.canonical()+")";
                case "NEG":return "(-"+a.canonical()+")";
                case "^":
                    // Deliberate disambiguation: numeric powers use y^3, not y^(3).
                    // Compound bases/exponents receive grouping and never create derivative notation.
                    if(a.kind.equals("V")&&a.value.equals("y")&&b.kind.equals("N"))
                        return "(y^"+b.value+")";
                    return "(("+a.canonical()+")^("+b.canonical()+"))";
                default:return "("+a.canonical()+kind+b.canonical()+")";
            }
        }
        String latex(){
            switch(kind){
                case "N":case "V":return value;
                case "C":return value.equals("pi")?"\\pi":"e";
                case "D":int n=Integer.parseInt(value);return n==1?"y'":n==2?"y''":n==3?"y'''":"y^{("+n+")}";
                case "NEG":return "\\left(-"+a.latex()+"\\right)";
                case "F":if(value.equals("sqrt"))return "\\sqrt{"+a.latex()+"}";if(value.equals("abs"))return "\\left|"+a.latex()+"\\right|";return "\\"+value+"\\left("+a.latex()+"\\right)";
                case "/":return "\\frac{"+a.latex()+"}{"+b.latex()+"}";
                case "^":return "\\left("+a.latex()+"\\right)^{"+b.latex()+"}";
                case "*":return "\\left("+a.latex()+"\\cdot "+b.latex()+"\\right)";
                default:return "\\left("+a.latex()+kind+b.latex()+"\\right)";
            }
        }
    }

    private static final class Parser {
        final List<Token> t; final List<String> notes; int p, depth;
        Parser(List<Token> t,List<String> notes){this.t=t;this.notes=notes;}
        Token at(int offset){return t.get(Math.min(t.size()-1,p+offset));}
        boolean eat(String k){if(at(0).is(k)){p++;return true;}return false;}
        Token expect(String k){Token n=at(0);if(!eat(k))throw fail("Ожидается «"+k+"» около позиции "+(n.pos+1)+", найдено «"+n.value+"».");return n;}
        boolean starts(){String s=at(0).kind;return s.equals("N")||s.equals("x")||s.equals("y")||s.equals("C")||s.equals("F")||s.equals("FRAC")||s.equals("(")||s.equals("{")||s.equals("D");}
        Node add(){Node n=mul();while(true){if(eat("+"))n=Node.binary("+",n,mul());else if(eat("-"))n=Node.binary("-",n,mul());else return n;}}
        Node mul(){Node n=unary();while(true){if(eat("*"))n=Node.binary("*",n,unary());else if(eat("/"))n=Node.binary("/",n,unary());else if(starts()){if(at(0).is("N")&&(at(-1).is("N")||at(-1).is("x")||at(-1).is("y")||at(-1).is("C")||at(-1).is("'")||at(-1).is(")")||at(-1).is("}")))throw fail("Число после числа, переменной или скобки без оператора. Уточните умножение, степень или штрих.");if(n.kind.equals("/"))note(notes,"После деления найден неявный множитель. Сверьте границы знаменателя и при необходимости добавьте скобки.");n=Node.binary("*",n,unary());}else return n;}}
        Node unary(){if(++depth>70)throw fail("Формула слишком глубоко вложена.");try{if(eat("+"))return unary();if(eat("-"))return Node.unary("NEG","-",unary());Node a=atom();if(eat("^"))return Node.binary("^",a,unary());return a;}finally{depth--;}}
        Node group(String open,String close){expect(open);Node n=add();expect(close);return n;}
        Node atom(){
            Token n=at(0);
            if(n.is("("))return group("(",")");
            if(n.is("{"))return group("{","}");
            if(eat("|")){
                Node x=add();expect("|");return Node.unary("F","abs",x);
            }
            if(n.is("N")){p++;return Node.atom("N",n.value);}
            if(n.is("C")){p++;return Node.atom("C",n.value);}
            if(eat("x"))return Node.atom("V","x");
            if(eat("y")){
                int primes=0;
                while(eat("'"))primes++;
                if(primes>0)return dependentNotation(derivative(primes));
                // DiffMath's native y^(n) means derivative, unlike y^n.
                // For OCR, explain the convention and require visual check.
                int saved=p;
                if(eat("^")){
                    boolean brace=eat("{");
                    if(eat("(")){
                        Token count=at(0);
                        if(count.is("N")&&integer(count.value)&&at(1).is(")")){
                            p+=2;if(brace&&!eat("}"))throw fail("Незакрытая запись порядка производной.");
                            int k=order(count.value);
                            note(notes,"Запись y^("+k+") предложена как производная "+k+"-го порядка по синтаксису DiffMath. Если это степень, исправьте на y^"+k+".");
                            return dependentNotation(derivative(k));
                        }
                    } else if(at(0).is("'")){
                        int k=0;while(eat("'"))k++;
                        if(brace)expect("}");return dependentNotation(derivative(k));
                    }
                    p=saved;
                }
                return dependentNotation(Node.atom("V","y"));
            }
            if(n.is("D"))return leibniz(false);
            if(eat("FRAC")){
                // \frac requires two braced arguments. A single derivative is recognized structurally.
                expect("{");
                if(at(0).is("D"))return leibniz(true);
                Node numerator=add();expect("}");
                Node denominator=group("{","}");
                return Node.binary("/",numerator,denominator);
            }
            if(n.is("F")){
                p++;Node arg;
                if(at(0).is("("))arg=group("(",")");
                else if(at(0).is("{"))arg=group("{","}");
                else {
                    if(at(0).is("N")||at(0).is("x")||at(0).is("y")||at(0).is("C")){
                        arg=atom();
                        if(at(0).is("^"))throw fail("Неясная степень аргумента "+n.value+". Добавьте скобки.");
                        note(notes,"Аргумент "+n.value+" без скобок предложен как один следующий символ/число. Сверьте границы аргумента.");
                        if(starts())note(notes,"После аргумента найден соседний множитель. Уточните, входит ли он в аргумент функции.");
                    }else throw fail("Добавьте скобки вокруг аргумента функции "+n.value+".");
                }
                return Node.unary("F",n.value,arg);
            }
            throw fail("Неожиданный элемент «"+n.value+"» около позиции "+(n.pos+1)+".");
        }
        Node dependentNotation(Node n){
            if(at(0).is("(")){
                if(at(1).is("x")&&at(2).is(")")){
                    p+=3;note(notes,"Запись y(x) или производная с аргументом (x) трактована как функция в точке x, не произведение. Если имелось в виду умножение, введите *x.");
                    if(n.kind.equals("V")&&at(0).is("'")){int k=0;while(eat("'"))k++;return derivative(k);}
                }
                else throw fail("Неясный аргумент после y: уточните функцию y(x), производную или явное умножение * (...).");
            }return n;
        }
        Node leibniz(boolean frac){
            expect("D");int k=1;
            if(eat("^"))k=readOrderLiteral();
            expect("y");if(frac){expect("}");expect("{");}else expect("/");
            expect("D");expect("x");int m=1;if(eat("^"))m=readOrderLiteral();
            if(frac)expect("}");if(k!=m)throw fail("Порядки производной в числителе и знаменателе различаются: "+k+" и "+m+".");
            note(notes,"Дробь Лейбница преобразована в производную y"+(k==1?"'":"^("+k+")")+". Сверьте числитель и знаменатель.");
            return derivative(k);
        }
        int readOrderLiteral(){boolean braces=eat("{");Token n=expect("N");if(braces)expect("}");return order(n.value);}
        static boolean integer(String n){return n.matches("[0-9]+");}
        static int order(String n){if(!integer(n))throw fail("Порядок производной должен быть целым.");try{return Integer.parseInt(n);}catch(NumberFormatException e){throw fail("Слишком большой порядок производной.");}}
        Node derivative(int n){if(n<1||n>MAX_ORDER)throw fail("Поддерживаются производные порядков 1–8. Найден порядок "+n+".");return Node.deriv(n);}
    }
}

