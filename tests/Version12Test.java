import org.diffmath.solver.Solver;
import org.diffmath.solver.patch.OcrReview;
public final class Version12Test{
    static int checks=0;
    static void ck(boolean ok,String msg){checks++;if(!ok)throw new AssertionError(msg);}
    static void bad(String s){try{Solver.order(s);throw new AssertionError("Mismatched Leibniz accepted: "+s);}catch(IllegalArgumentException ex){checks++;}}
    public static void main(String[] args){
        bad("dy/dx^2=0");bad("d^2y/dx=0");bad("d^3y/dx^2=0");bad("d^0y/dx^0=0");
        ck(Solver.order("d^1y/dx^1=0")==1,"explicit first order");
        ck(Solver.order("dy/dx^1=0")==1,"default numerator first order");
        Solver.Result exact=Solver.solveHigher("y'''=6",0.,new double[]{0,0,0},1);
        ck(exact.finalLatex.endsWith("=x^{3}"),exact.finalLatex);
        Solver.Result approximate=Solver.solveHigher("y^(4)+y=0",null,null,1);
        ck(approximate.finalLatex.contains("\\approx"),approximate.finalLatex);
        Solver.Result high=Solver.solveHigher("y^(8)=40320",0.,new double[8],1);
        ck(high.finalLatex.endsWith("=x^{8}"),high.finalLatex);
        for(String raw:new String[]{"\\frac { d^{3} y } { d x^{3} }=6","y^{(3)}=6","y'''(x)=6","y(x)'''=6","\\mathit{y}^{\\prime\\prime}=0","y'=y^3","y'=\\frac{1}{y^2}","y'=\\sin(x+y)"}) {
            OcrReview.Result review=OcrReview.review(raw);
            ck(review.valid,raw+" -> "+review.error);
            ck(Solver.order(review.canonical)==review.order,"Native solver parser disagrees with OCR: "+review.canonical);
        }
        ck(!OcrReview.review("y'=x2").valid,"do not infer exponent");
        ck(OcrReview.reviewModel("y'''=4 0 3 2 0").valid,"tokenized model digits");
        ck(OcrReview.reviewModel("y'=0 . 5").canonical.contains("0.5"),"tokenized decimal");
        ck(!OcrReview.review("y'=4 0").valid,"generic OCR must reject ambiguous digits");
        ck(OcrReview.reviewModel("\\mathrm { y ^ { \\prime } = x + y }").canonical.equals("y'=(x+y)"),"equation-wide OCR font wrapper");
        ck(OcrReview.reviewModel("\\mathbf{\\frac{\\mathrm{d}^3 y}{d x^3}=6}").canonical.equals("y^(3)=6"),"nested OCR font wrappers");
        ck(!OcrReview.reviewModel("\\mathrm{y'=\\input{x}}").valid,"unsafe command in wrapper rejected");
        ck(!OcrReview.reviewModel("\\mathrm{y'=x").valid,"unclosed style wrapper rejected");
        ck(!OcrReview.reviewModel("\\text{y'=x}").valid,"free text still rejected");
        System.out.println("Version12Test: "+checks+" checks passed");
    }
}
