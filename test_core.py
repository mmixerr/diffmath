from pathlib import Path
import os,subprocess,tempfile
os.chdir(Path(__file__).resolve().parent)
jdk=Path(os.environ['JAVA_HOME'])/'bin'
src=Path('app/src/main/java/org/diffmath/solver')
tests=sorted(Path('tests').rglob('*.java'))
with tempfile.TemporaryDirectory() as output:
    subprocess.run([jdk/'javac','-encoding','UTF-8','-d',output,src/'Solver.java',*sorted((src/'patch').glob('*.java')),*tests],check=True)
    for test in tests:
        name=('org.diffmath.solver.patch.' if test.parent.name=='patch' else '')+test.stem
        subprocess.run([jdk/'java','-Dfile.encoding=UTF-8','-cp',output,name],check=True)
