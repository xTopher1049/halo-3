import cairosvg,io
from PIL import Image,ImageDraw,ImageFont
G={'H':('M0 0H34V44H82V0H116V130H82V76H34V130H0Z',116),
'3':('M0 0H98L116 16V54L107 65L116 76V114L98 130H0V101H82V79H30V51H82V29H0Z',116),
'T':('M0 0H120V32H77V130H43V32H0Z',120),
'M':('M0 0H36L68 50L100 0H136V130H103V62L68 118L33 62V130H0Z',136)}
D='''<defs>
<radialGradient id="bg" cx=".5" cy=".42" r=".75"><stop offset="0" stop-color="#1f7c86"/><stop offset=".55" stop-color="#114452"/><stop offset="1" stop-color="#081b28"/></radialGradient>
<linearGradient id="si" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#f6f9fb"/><stop offset=".3" stop-color="#9aa6af"/><stop offset=".5" stop-color="#eef2f5"/><stop offset=".72" stop-color="#7f8b95"/><stop offset="1" stop-color="#d9e0e5"/></linearGradient>
<linearGradient id="go" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#ffe6a0"/><stop offset=".5" stop-color="#d9a13b"/><stop offset="1" stop-color="#8f5f16"/></linearGradient>
<linearGradient id="ch" x1="0" y1="0" x2="0" y2="130" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="#ffffff"/><stop offset=".47" stop-color="#d3dde4"/><stop offset=".5" stop-color="#6f7e8b"/><stop offset=".56" stop-color="#8d9ba7"/><stop offset="1" stop-color="#fbfdfe"/></linearGradient>
</defs>'''
def word(w,cx,cy,scale,gap=30,tall=1):
    W=sum(G[c][1] for c in w)+gap*(len(w)-1); o=[]
    for st,col,sw in ((1,'#050d14',26),(1,'url(#go)',11),(0,'url(#ch)',0)):
        x=0
        for c in w:
            o.append(f'<path transform="translate({x} 0)" d="{G[c][0]}" '+(f'fill="{"#d9a13b" if sw==11 else col}" stroke="{"#d9a13b" if sw==11 else col}" stroke-width="{sw}" stroke-linejoin="round"' if st else f'fill="{col}"')+'/>'); x+=G[c][1]+gap
    return f'<g transform="translate({cx-W*scale/2} {cy-65*scale*tall}) scale({scale} {scale*tall})">'+''.join(o)+'</g>'
one=lambda s:word('H3TM',512,512,s,tall=1.5)
two=lambda s:word('H3',512,512-82*s,s,gap=34)+word('TM',512,512+82*s,s,gap=24)
def framed(art): return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024">{D}<rect width="1024" height="1024" rx="220" fill="#0b141b"/><rect x="10" y="10" width="1004" height="1004" rx="212" fill="url(#si)"/><rect x="66" y="66" width="892" height="892" rx="164" fill="#0b141b"/><rect x="76" y="76" width="872" height="872" rx="156" fill="url(#go)"/><rect x="92" y="92" width="840" height="840" rx="142" fill="url(#bg)"/>{art}</svg>'
# what the phone masks: its visible part is the middle 72 of 108
def layer(art): return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024">{D}<rect width="1024" height="1024" fill="url(#bg)"/>{art}</svg>'
def rim(art): return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1024 1024">{D}<circle cx="512" cy="512" r="512" fill="url(#si)"/><circle cx="512" cy="512" r="462" fill="#0b141b"/><circle cx="512" cy="512" r="454" fill="url(#go)"/><circle cx="512" cy="512" r="440" fill="url(#bg)"/>{art}</svg>'
def png(s,n): return Image.open(io.BytesIO(cairosvg.svg2png(s.encode(),output_width=n*4,output_height=n*4))).convert('RGBA').resize((n,n),Image.LANCZOS)
def circ(im):
    n=im.width; m=Image.new('L',(n*4,n*4),0); ImageDraw.Draw(m).ellipse((0,0,n*4,n*4),fill=255); im=im.copy(); im.putalpha(m.resize((n,n),Image.LANCZOS)); return im
A={'A':(framed(one(1.27)),rim(one(1.27))),'B':(framed(two(2.2)),rim(two(1.98)))}
if __name__=='__main__':
    S=Image.new('RGB',(930,970),'#1c2a33'); d=ImageDraw.Draw(S)
    try: f=lambda z:ImageFont.truetype('/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf',z); f(10)
    except OSError: f=lambda z:ImageFont.load_default(z)
    for r,(k,t) in enumerate((('A','A. One line'),('B','B. Stacked (the one in use)'))):
        y=60+r*480; sq,ro=A[k]; d.text((40,y-40),t,font=f(26),fill='#edf4f8')
        S.paste(png(sq,380),(40,y),png(sq,380)); x=470
        for lab,n in (('Home screen (Pixel round)',200),('',96),('',54)):
            i=circ(png(ro,n)); S.paste(i,(x,y+30+(200-n)//2),i); x+=n+34
        d.text((470,y),'On a Pixel home screen, large to small',font=f(17),fill='#b2c2cf')
        x=470; d.text((470,y+262),'Launcher header and startup screen',font=f(17),fill='#b2c2cf')
        for n in (96,54): i=png(sq,n); S.paste(i,(x,y+292),i); x+=n+34
    S.save('H3TM-icon-preview.png')
