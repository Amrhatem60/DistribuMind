/** Browser text shaping for Arabic and mixed-direction PDF text runs. Financial numbers and IDs remain PDF text. */
export async function prepareArabicDocumentText(fontUrl) {
  const font=new FontFace('Invoice Arabic',`url(${fontUrl})`)
  await font.load()
  document.fonts.add(font)
  return {
    render(value,{width,fontSize,bold,color,alignment}) {
      const canvas=document.createElement('canvas')
      const context=canvas.getContext('2d')
      const fontStyle=`${bold?'bold':'normal'} ${fontSize}px "Invoice Arabic", Arial, sans-serif`
      context.font=fontStyle
      const lines=[]
      for(const paragraph of value.split(/\r?\n/)){
        let line=''
        for(const word of paragraph.split(/\s+/)){
          const candidate=line?`${line} ${word}`:word
          if(context.measureText(candidate).width<=width-2){line=candidate;continue}
          if(line)lines.push(line)
          line=''
          if(context.measureText(word).width<=width-2){line=word;continue}
          for(const {segment} of new Intl.Segmenter('ar-EG',{granularity:'grapheme'}).segment(word)){
            if(line&&context.measureText(line+segment).width>width-2){lines.push(line);line=''}
            line+=segment
          }
        }
        lines.push(line)
      }
      const contentWidth=Math.max(2,Math.min(width,Math.ceil(Math.max(...lines.map(line=>context.measureText(line).width)))+2))
      const lineHeight=Math.ceil(fontSize*1.65)
      const scale=3
      canvas.width=contentWidth*scale
      canvas.height=Math.max(1,lines.length)*lineHeight*scale
      context.scale(scale,scale)
      context.font=fontStyle
      context.fillStyle=color
      context.textBaseline='middle'
      context.textAlign=alignment==='right'?'right':'left'
      lines.forEach((line,index)=>{
        const firstLetter=line.match(/\p{Letter}/u)?.[0]
        context.direction=firstLetter&&/\p{Script=Arabic}/u.test(firstLetter)?'rtl':'ltr'
        context.fillText(line,alignment==='right'?contentWidth-1:1,(index+.5)*lineHeight)
      })
      return {image:canvas.toDataURL('image/png'),width:contentWidth}
    },
    dispose(){document.fonts.delete(font)},
  }
}
