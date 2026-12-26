#!/usr/bin/env python3
"""patch.py OFFICIAL.apk OUT stick.bin classes.dex classes2.dex libhalo3tuning.so more.bin more.txt bots.bin bots.txt (0.13.5 only; run by build.sh)"""
import os,sys,struct,zipfile,zlib,hashlib
src,dst=sys.argv[1:3]; stick,hooks,dex,dex2,helper,more=[open(x,'rb').read() for x in sys.argv[3:9]]; bots=open(sys.argv[10],'rb').read(); BOTS={n:int(a,16) for a,n in (l.split() for l in open(sys.argv[11]))}; MORE={n:int(a,16) for a,n in (l.split() for l in open(sys.argv[9]))}
OLD='io.github.summers_aaron.halo3'; NEW='io.github.xtopher1049.halo3'
PAD=0x1362460
MOD='9' # the mod's own number, after the game's: raise it for each release, and name the release's tag the same (v0.13.5.1)
REPO='xTopher1049/Halo3-TophersMod' # where the launcher looks for updates
def patch_so(b):
    assert hashlib.sha256(b).hexdigest()=='217b305c150333c8f3b1768d1907a8388472a10cb37da8285bed86a767beb9a8','this patch only fits the 0.13.5 build'
    b=bytearray(b); T=0x4000
    w=lambda va:struct.unpack_from('<I',b,va-T)[0]
    def put(va,x): struct.pack_into('<I',b,va-T,x)
    # 1. stick scaling
    assert w(0x9b81ec)==0x79c023e9 and len(stick)<=0x1f0
    assert len(stick)==0x78 and len(hooks)==0x174
    body=stick+hooks
    b[0x9b81ec-T:0x9b83dc-T]=body+b'\x1f\x20\x03\xd5'*((0x1f0-len(body))//4)
    for i,(f,first) in enumerate(((0x1176740,0xf81f0ff2),(0x1176818,0xa9b97bfd),(0x1179160,0xa9ba7bfd))):
        assert w(f)==first==struct.unpack_from('<I',hooks,28*i+20)[0],(hex(f),hex(w(f)),hex(first))
        put(f,0x14000000|((0x9b8264+28*i-f)>>2&0x3ffffff))
    # one instruction each, replaced by a call: single sounds' 0 dB cap (start, update), loops' volume, left/right
    for va,old,at in ((0xe70f04,0x1e2e7800,112),(0xe711bc,0x1e2e7800,112),(0xe65650,0xbd0063e0,84),(0xa8f788,0x7100071f,140),
                      (0x93f348,0xb9400353,168),
                      (0xfefa38,0xb95982a8,196),
                      # a light about to go into a view's list of simple lights
                      (0xd3b130,0xb990466a,224),
                      # a player's running speed
                      (0xb4e304,0x1e202920,252),
                      # a starting sound's wait for the speed of sound
                      (0xe6b2e8,0x1e380014,280),
                      # a character's vertical stick input, cleared before its speed is worked out
                      (0xb51480,0xb901fb3f,308),
                      # the gun's bob while its owner moves: strength and rate
                      (0xa064a4,0xd63f0100,336),(0xa09bbc,0x1e210800,336)):
        assert w(va)==old,(hex(va),hex(w(va)))
        put(va,0x94000000|((0x9b8264+at-va)>>2&0x3ffffff))
    # the later ones (more.s), in the place of a function that nothing calls, branches into or points to
    cave,size=0x7be95c,0x2ac
    assert hashlib.sha256(b[cave-T:cave-T+size]).hexdigest()=='d6754cda9d3c39272a488cae4689d12c05b320612445e896a582077a173c1276' and len(more)<=size
    b[cave-T:cave-T+size]=more+b'\0'*(size-len(more))
    for va,old,name in ((0xa06370,0x97f7a74e,'settle'),(0xa068d8,0x39400388,'pose'), # a gun's pose: its animation, and once all is laid over it
                        (0x9f2ee8,0xb9000268,'reticle'),(0xae2f48,0x1e20294a,'shot'), # the size of the reticle, and a shot's recoil
                        (0xae86e0,0x1e222800,'spread'),(0xae8c6c,0x2a0003f4,'born'), # how far a bullet strays, and a bullet just made
                        (0xad3bc0,0xbd411b44,'range'),(0xad9ff8,0x2d408742,'cone')): # how far it goes, and the spread of pellets
        assert w(va)==old,(hex(va),hex(w(va)))
        put(va,0x94000000|((MORE['more_'+name]-va)>>2&0x3ffffff))
    assert w(0x11a271c)==0x97ff2145; put(0x11a271c,0x94000000|((MORE['more_rumble']-0x11a271c)>>2&0x3ffffff)) # the motors of a controller
    assert w(0x11a26f8)==0x97ff43ba; put(0x11a26f8,0x52800020) # whether the game's Controller Rumble is on: Vibration, in the helper, decides
    for va,old,name in ((0x8261b0,0xbd401d00,'center'),(0xf9388c,0x79007a7f,'dress')): # the crosshair's height, and a bot's armor
        assert w(va)==old,(hex(va),hex(w(va)))
        put(va,0x94000000|((MORE['more_'+name]-va)>>2&0x3ffffff))
    assert w(0x9d545c)==0xa9bf4ffe; put(0x9d545c,0x14000000|((MORE['more_unlock']-0x9d545c)>>2&0x3ffffff)) # whether a piece of armor has been earned
    assert w(0xa24c98)==0x79c04901; put(0xa24c98,0x14000000|((MORE['more_choice']-0xa24c98)>>2&0x3ffffff)) # where some dialogs start
    # the bots' levels (bots.s), in the place of three functions that nothing uses
    cave,size=0xf95698,0x334
    assert hashlib.sha256(b[cave-T:cave-T+size]).hexdigest()=='d11bd613f47cf06a4a2c69b1852a37618f8511b1a26727ab177a20132700d954' and len(bots)<=size
    b[cave-T:cave-T+size]=bots+b'\0'*(size-len(bots))
    for i,(f,first) in enumerate(((0xf945e0,0xd10583ff),(0xf95430,0xf81c0ffe),(0xf959cc,0xd10543ff),(0xf95fdc,0xd103c3ff))):
        assert w(f)==first==struct.unpack_from('<I',bots,28*i+20)[0],(hex(f),hex(w(f)),hex(first))
        put(f,0x14000000|((cave+28*i-f)>>2&0x3ffffff))
    for va,old,name in ((0xf9674c,0x8b080123,'name'),(0xf969f8,0xb9400aa8,'next'),(0xfb3650,0xbd01c3e0,'sway'),(0xf8f0e8,0x52800048,'first')):
        assert w(va)==old,(hex(va),hex(w(va))); put(va,0x94000000|((BOTS['bots_'+name]-va)>>2&0x3ffffff))
    assert w(0xa2e16c)==0x528000a0 and w(0xa2e180)==0x528000c8; put(0xa2e16c,0x52800100); put(0xa2e180,0x52800128) # eight levels for all bots, and for one also the default
    # waits up to 100 ms were left out; now up to 20 (sound_delay leaves out the rest for anything but guns)
    assert w(0xe6b678)==0x7101969f; put(0xe6b678,0x7100569f)
    # the main menu's last entry, for leaving, stays on (it switches off the one after it, which is off anyway)
    assert w(0xa37c94)==0x528020c2; put(0xa37c94,0x52803f42)
    # 2. first person and vehicle cameras read our values
    def redirect(adrp,ldr,rn,rt,target):
        p=(target>>12)-(adrp>>12)
        assert w(adrp)&0x9f00001f==0x90000000|rn and w(ldr)&0xffc003ff==0xbd400000|rn<<5|rt
        put(adrp,0x90000000|(p&3)<<29|(p>>2&0x7ffff)<<5|rn); put(ldr,0xbd400000|(target&0xfff)//4<<10|rn<<5|rt)
    redirect(0x826258,0x826264,8,1,PAD+4)
    redirect(0x828480,0x82848c,9,9,PAD+8)
    # 3. our values, in the alignment gap between .data and .bss
    ph=64+56*4; t,f,off,va,_,fs,ms,al=struct.unpack_from('<IIQQQQQQ',b,ph)
    assert (t,off,va,fs)==(1,0x1277000,0x1283000,0xdf460)
    struct.pack_into('<Q',b,ph+32,fs+0x20)
    struct.pack_into('<hhffIff8x',b,off+fs,1638,1638,1.0,1.22173047,0x3b465a44,1.0,1.0)
    return bytes(b)

def patch_xml(d,m,A=8,more=()):
    '''new texts for a binary XML file (its string pool is at 8) or the resource table (at 12)'''
    t,h,s,n,sc,f,ss,st=struct.unpack_from('<HHIIIIII',d,A)
    assert t==1 and sc==0; u8=f&256
    S=[]
    for i in range(n):
        o=A+ss+struct.unpack_from('<I',d,A+28+4*i)[0]
        if u8:
            assert d[o]<128 and d[o+1]<128; S.append(d[o+2:o+2+d[o+1]].decode()); continue
        l=struct.unpack_from('<H',d,o)[0]
        S.append(d[o+2:o+2+2*l].decode('utf-16le'))
    N=[m(x) for x in S]+list(more); n=len(N)
    off=[];data=b''
    for x in N:
        off.append(len(data))
        if u8: assert len(x)<128; data+=bytes([len(x),len(x.encode())])+x.encode()+b'\0'; continue
        data+=struct.pack('<H',len(x))+x.encode('utf-16le')+b'\0\0'
    data+=b'\0'*(-len(data)%4); size=28+4*n+len(data)
    pool=struct.pack('<HHIIIIII',1,28,size,n,0,f&~1,28+4*n,0)+struct.pack('<%dI'%n,*off)+data
    out=pool+d[A+s:]
    print([ (a,c) for a,c in zip(S,N) if a!=c])
    return d[:4]+struct.pack('<I',A+len(out))+d[8:A]+out
def permit(d,permission):
    '''one more <uses-permission>, made from the last one there'''
    d=patch_xml(d,manifest,more=[permission]); o=8; n=struct.unpack_from('<I',d,16)[0]; at=None
    def text(i): p=8+struct.unpack_from('<I',d,28)[0]+struct.unpack_from('<I',d,36+4*i)[0]; return d[p+2:p+2+2*struct.unpack_from('<H',d,p)[0]].decode('utf-16le')
    while o<len(d):
        t,h,s=struct.unpack_from('<HHI',d,o)
        if t==0x102 and text(struct.unpack_from('<I',d,o+20)[0])=='uses-permission': at=o
        o+=s
    s=struct.unpack_from('<I',d,at+4)[0]; e=at+s; t,h,z=struct.unpack_from('<HHI',d,e)
    assert t==0x103 and struct.unpack_from('<H',d,at+28)[0]==1 and s==56
    x=bytearray(d[at:e+z]); struct.pack_into('<I',x,36+8,n-1); struct.pack_into('<I',x,36+16,n-1)
    d=d[:e+z]+bytes(x)+d[e+z:]
    return d[:4]+struct.pack('<I',len(d))+d[8:]
def manifest(x):
    if x==OLD: return NEW
    if x.startswith('.Halo3') or x in('.InstallResultActivity','.PrewarmService'): return OLD+x
    if x=='Halo 3': return "Halo3 - Topher's Mod"
    if x=='v0.13.5': return x+'.'+MOD
    return x

# our icon: a round one that fills the home screen's shape, in place of the old one's gradient, and a square one in the app
ICONS={'res/drawable/$halo3_mark__0.xml':'home.png','res/drawable/halo3_mark.xml':'mark.png'}
def icon(d):
    # the picture is the background, so that every phone cuts it to its own shape; nothing is in front
    d=bytearray(d); back,drawable=[[i for i in range(0,len(d)-7,4) if d[i:i+8]==struct.pack('<HBBI',8,0,1,k)] for k in(0x7f010000,0x7f020001)]; inset=[i for i in range(0,len(d)-7,4) if d[i:i+8]==struct.pack('<HBBI',8,0,6,0xf5c2930)]
    assert len(back)==len(drawable)==len(inset)==1
    struct.pack_into('<I',d,back[0]+4,0x7f020000); struct.pack_into('<I',d,drawable[0]+4,0x0106000d); # android.R.color.transparent
    struct.pack_into('<I',d,inset[0]+4,0)
    return bytes(d)
zi=zipfile.ZipFile(src); out=open(dst,'wb'); cd=b''; cnt=0
items=[(i.filename,i.compress_type,None) for i in zi.infolist()]+[('classes2.dex',8,dex2),('lib/arm64-v8a/libhalo3tuning.so',0,helper)]
for name,ctype,d in items:
    if name.startswith('META-INF/'): continue
    if d is None: d=zi.read(name)
    if name=='classes.dex': d=dex
    if name in ICONS: d=open(os.path.join(os.path.dirname(os.path.abspath(__file__)),'src/icon',ICONS[name]),'rb').read(); name=name[:-4]+'.png'; ctype=0
    elif name=='res/mipmap-anydpi-v26/halo3.xml': d=icon(d)
    if name.endswith('/libhalo3.so'): d=patch_so(d)
    elif name=='assets/update-url.txt': assert d.count(b'summers-aaron/halo-3')==1; d=d.replace(b'summers-aaron/halo-3',REPO.encode())
    elif name=='AndroidManifest.xml': d=permit(d,'android.permission.VIBRATE')
    elif name=='res/xml/shortcuts.xml': d=patch_xml(d,lambda x:NEW if x==OLD else x)
    elif name=='resources.arsc': d=patch_xml(d,lambda x:'Launcher Settings' if x=='Setup & Updates' else x[:-4]+'.png' if x in ICONS else x,12)
    st=ctype==0; c=d
    if not st: z=zlib.compressobj(9,8,-15); c=z.compress(d)+z.flush()
    fn=name.encode(); pos=out.tell(); ex=b''
    if st:
        a=16384 if fn.endswith(b'.so') else 4
        p=-(pos+30+len(fn)+6)%a; ex=struct.pack('<HHH',0xd935,2+p,a)+b'\0'*p
    hd=struct.pack('<HHHHHIII',0x0,ctype,0,0x21,0,0,0,0)
    core=struct.pack('<HHHHHIIIH',20,0,ctype,0,0x21,zlib.crc32(d),len(c),len(d),len(fn))
    out.write(b'PK\3\4'+core+struct.pack('<H',len(ex))+fn+ex+c)
    cd+=b'PK\1\2'+struct.pack('<H',20)+core+struct.pack('<HHHHII',0,0,0,0,0,pos)+fn; cnt+=1
p=out.tell(); out.write(cd+b'PK\5\6'+struct.pack('<HHHHIIH',0,0,cnt,cnt,len(cd),p,0)); out.close()
