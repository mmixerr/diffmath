import org.diffmath.solver.patch.OcrReview;
import org.diffmath.solver.Solver;
public class PrimeAmbiguityTest {
 public static void main(String[] args){
  int count=0;
  for(String raw:new String[]{"y ^ { 1 1 } + y ^ { \\prime }=0","\\mathrm{y} ^ {1 1 1} + y'=0","y^{1 1 1 1} + y''=0","y ^ { 1 1 } - x y = 0","y ^ {1} + y''=0"}){
   OcrReview.Result r=OcrReview.reviewModel(raw);if(r.valid||r.error==null||!r.requiresConfirmation)throw new AssertionError(raw);count++;
  }
  for(String raw:new String[]{"y^11+y'=0","y^111+y'=0","y''+y'=0","y'=4 0 3 2 0","y'=0 . 5"}){
   OcrReview.Result r=OcrReview.reviewModel(raw);if(!r.valid||Solver.order(r.canonical)<1)throw new AssertionError(raw+" : "+r.error);count++;
  }
  if(!OcrReview.review("y^11+y'=0").valid||!OcrReview.review("y^1+y''=0").valid||!OcrReview.review("y''+y'=0").valid)throw new AssertionError("manual path broken");count+=3;
  System.out.println("Prime ambiguity: "+count+" checks passed");
 }
}
