"use strict";
function renderRows(tex,block){
  const options={displayMode:true,throwOnError:true,trust:false,strict:"error",
      maxExpand:300,maxSize:12,output:"htmlAndMathml"};
  katex.render(tex,block,options);
  if(block.scrollWidth<=block.clientWidth+2||tex.includes("\\begin"))return;
  let depth=0,start=0;
  const lines=[];
  for(let i=0;i<tex.length;i++){
    const c=tex[i];
    if("({[".includes(c))depth++;
    if(")}]".includes(c))depth--;
    if(depth===0 && i-start>9 && (c==="+"||c==="-"||tex.startsWith("\\qquad",i)||c==="=")){
      lines.push(tex.slice(start,i));start=i;
    }
  }
  if(!lines.length)return;
  lines.push(tex.slice(start));
  const split=document.createElement("div");
  for(let line of lines){
    const row=document.createElement("div");
    katex.render(line.replace(/^\\qquad/,""),row,options);
    split.append(row);
  }
  block.replaceChildren(split);
}
(async function(){
  const payload=JSON.parse(document.getElementById("payload").textContent);
  const root=document.getElementById("sheet");
  let rendered=0;
  payload.forEach(([text,tex],i)=>{
    const part=document.createElement("section");
    root.append(part);
    if(text){
      const label=document.createElement("div");
      label.textContent=(i+1)+". "+text;
      part.append(label);
    }
    if(tex && tex.length<12000){
      const block=document.createElement("div");
      block.className="formula";
      part.append(block);
      try{renderRows(tex,block);rendered++;}
      catch(_){block.remove();}
    }
  });
  await document.fonts.ready;
  document.title=rendered?"ready":"plain";
})();
