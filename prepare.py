"""Restore pinned build assets. Pass --cache DIR for previously downloaded files."""
from pathlib import Path
import argparse,hashlib,urllib.request,tarfile,json,shutil
root=Path(__file__).resolve().parent
assets=root/'app/src/main/assets'
parser=argparse.ArgumentParser()
parser.add_argument('--cache',type=Path,default=root/'.downloads')
cache=parser.parse_args().cache
cache.mkdir(parents=True,exist_ok=True)
def fetch(name,url,digest):
    p=cache/name
    if not p.exists():
        temp=p.with_suffix(p.suffix+'.part')
        with urllib.request.urlopen(url,timeout=120) as r,temp.open('wb') as f:
            shutil.copyfileobj(r,f)
        if hashlib.sha256(temp.read_bytes()).hexdigest()!=digest:raise ValueError(name)
        temp.replace(p)
    if hashlib.sha256(p.read_bytes()).hexdigest()!=digest:raise ValueError(name)
    return p
ocr=assets/'ocr'
ocr.mkdir(exist_ok=True)
for variant,sums in {
 'small':['4982c38cbed338e5bdc24420322128c63bef7199415eb8662c74a32fbdf665d8','6fb715a5e9b840b0e4b8f9cb98dbe815f5563c18c49ed8938d630e145820140e'],
 'tiny':['cf6cc98a54c97254adee4e251f56af2da045062503663b001a254303dab2aa97','b765a9c522f43cff7dcc6379e9c39dfc441d6ee189822cb71be8f5e7cd703a69']}.items():
    base=f'https://github.com/AquilaIgnis/viveNotes/releases/download/models-unimernet-{variant}-v1/'
    for part,digest in zip(['encoder','decoder'],sums):
        name=f'unimernet-{variant}-{part}-int8.onnx'
        shutil.copyfile(fetch(name,base+name,digest),ocr/name)
tokenizer=fetch('tokenizer.json','https://huggingface.co/wanderkid/unimernet_small/resolve/82cb85440138c2038680fca410c8f70bb7343d6d/tokenizer.json','02c318d9cfa95bf323371762b8f838a82709530274d36dba6eca880f0add6cc4')
v=json.loads(tokenizer.read_text(encoding='utf8'))['model']['vocab']
b=list(range(33,127))+list(range(161,173))+list(range(174,256))
dec={chr(i):i for i in b}
dec.update({chr(256+i):x for i,x in enumerate(j for j in range(256) if j not in b)})
with (ocr/'vocab.bin').open('wb') as f:
    for s,idx in sorted(v.items(),key=lambda z:z[1]):
        t=bytes(dec.get(x,63) for x in s)
        f.write(len(t).to_bytes(2,'big')+t)
if hashlib.sha256((ocr/'vocab.bin').read_bytes()).hexdigest()!='6ce52bae7c650170ea796d008f4bd73934ddecf27b65d0cc380a96242460211b':raise ValueError('vocab')
bundle=fetch('katex.tgz','https://registry.npmjs.org/katex/-/katex-0.16.25.tgz','02d90b1189affc2db16cda01dda5c9fbb7a9fc3767dae0ef542560a7f16c642f')
with tarfile.open(bundle) as archive:
    for m in archive:
        if not m.isfile():continue
        path=Path(m.name)
        if m.name in ('package/dist/katex.min.css','package/dist/katex.min.js') or (path.parent==Path('package/dist/fonts') and path.suffix=='.woff2'):
            target=assets/'katex'/path.relative_to('package/dist')
            target.parent.mkdir(exist_ok=True)
            target.write_bytes(archive.extractfile(m).read())
print('Assets ready')

