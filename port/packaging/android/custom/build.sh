#!/usr/bin/env bash
# build.sh OFFICIAL.apk OUT.apk : needs clang, lld, apktool, dalvik-exchange, apksigner, android-23 jar
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); in=$(realpath "$1"); out=$(realpath -m "$2"); w=$(mktemp -d)
# your own signing key; keep it: an app only updates over one signed with the same key. See README.md.
ks=$(realpath "${KEYSTORE:?set KEYSTORE to your signing key}"); export KEYSTORE_PASS="${KEYSTORE_PASS:?set KEYSTORE_PASS to its password}"
trap 'rm -rf "$w"' EXIT; cd "$w"
# stick routine: link at its real address so adrp resolves
sed 's/^\.equ PAD.*//; s/PADSYM/pad/; s/^start:/.globl start\nstart:/' "$here/src/stick.s" > stick.s
clang --target=aarch64-linux-android28 -c stick.s -o stick.o
ld.lld -o stick.elf stick.o -Ttext=0x9b81ec --defsym=pad=0x1362000 -e start --noinhibit-exec
llvm-objcopy-18 -O binary -j .text stick.elf stick.bin 2>/dev/null || llvm-objcopy -O binary -j .text stick.elf stick.bin
# entry hooks, right after the stick routine
clang --target=aarch64-linux-android28 -c "$here/src/hooks.s" -o hooks.o
ld.lld -o hooks.elf hooks.o -Ttext=0x9b8264 --defsym=pad=0x1362000 --defsym=f0=0x1176740 --defsym=f1=0x1176818 --defsym=f2=0x1179160 -e stub_0
llvm-objcopy-18 -O binary -j .text hooks.elf hooks.bin 2>/dev/null || llvm-objcopy -O binary -j .text hooks.elf hooks.bin
# and the later ones, in the place of a function that nothing uses
clang --target=aarch64-linux-android28 -c "$here/src/more.s" -o more.o
ld.lld -o more.elf more.o -Ttext=0x7be95c --defsym=pad=0x1362000 --defsym=frame=0x7f00a8 --defsym=choice_back=0xa24c9c --defsym=rumble_plain=0x116ac30 --defsym=unlock_back=0x9d5460 -e more_settle
llvm-objcopy-18 -O binary -j .text more.elf more.bin 2>/dev/null || llvm-objcopy -O binary -j .text more.elf more.bin
clang --target=aarch64-linux-android28 -c "$here/src/bots.s" -o bots.o
ld.lld -o bots.elf bots.o -Ttext=0xf95698 --defsym=pad=0x1362000 --defsym=ready=0xf8efd4 $(grep -oE "a_[0-9a-f]+" "$here/src/bots.s" | sort -u | sed "s/a_\(.*\)/--defsym=a_\1=0x\1/") -e start
llvm-objcopy-18 -O binary -j .text bots.elf bots.bin 2>/dev/null || llvm-objcopy -O binary -j .text bots.elf bots.bin
llvm-nm bots.elf | awk '/bots_/{print $1, $3}' > bots.txt
llvm-nm more.elf | awk '/more_/{print $1, $3}' > more.txt
# helper library
stub() { local so=$1; shift; for f in "$@"; do printf '.globl %s\n.type %s,%%function\n%s: ret\n' $f $f $f; done > st.s; clang --target=aarch64-linux-android28 -c st.s -o st.o; ld.lld -shared -soname $so -o $so st.o; }
stub libdl.so dlopen dlsym; stub liblog.so __android_log_write
stub libc.so ioctl open read pread write close rename mprotect malloc free memset memcpy strcmp clock_gettime
clang --target=aarch64-linux-android28 -O2 -fPIC -ffreestanding -fno-builtin -Wall -fvisibility=hidden -c "$here/src/tuning.c" -o tuning.o
clang --target=aarch64-linux-android28 -O2 -fPIC -ffreestanding -fvisibility=hidden -DPORT_MS_ABI= -c "$here/src/xma_decoder.c" -o xma.o
clang --target=aarch64-linux-android28 -c "$here/src/cap.s" -o cap.o
ld.lld -shared -soname libhalo3tuning.so --no-undefined -z max-page-size=16384 --hash-style=both -s -o libhalo3tuning.so tuning.o xma.o cap.o libdl.so liblog.so libc.so
# java
mkdir cls jstub; printf "package io.github.summers_aaron.halo3; final class GameIni { GameIni(java.io.File f) throws java.io.IOException {} String get(String a, String b, String c) { return c; } }" > jstub/GameIni.java
printf 'package io.github.summers_aaron.halo3; final class Updates { final String version = null; Updates(android.content.Context c) {} String endpoint() throws java.io.IOException { return null; } boolean includePrereleases() { return false; } }' > jstub/Updates.java
printf 'package io.github.summers_aaron.halo3; final class Release { static final class Asset {} String tag; Asset apk; Release(String s, boolean b) throws java.io.IOException {} static java.net.URL url(String s) throws java.io.IOException { return null; } static String text(java.net.URL u) throws java.io.IOException { return null; } static boolean newer(String a, String b, boolean c) { return false; } }' > jstub/Release.java
# newer than the jar we compile against
mkdir -p jstub/android; printf 'package android.os; public abstract class VibrationEffect { public static final int DEFAULT_AMPLITUDE = -1; public static VibrationEffect createOneShot(long ms, int amplitude) { return null; } }' > jstub/android/VibrationEffect.java
printf 'package android.os; public abstract class Vibrator { public abstract boolean hasVibrator(); public abstract boolean hasAmplitudeControl(); public abstract void cancel(); public abstract void vibrate(VibrationEffect e, android.media.AudioAttributes a); }' > jstub/android/Vibrator.java
javac -nowarn -source 8 -target 8 -bootclasspath /usr/share/java/com.android.android-23.jar -d cls "$here/src/Tuning.java" "$here/src/UsbPad.java" "$here/src/Shake.java" "$here/src/Meter.java" jstub/*.java jstub/android/*.java 2>&1 | grep -v -i "warning\|JAVA_" || true; ls cls/io/github/summers_aaron/halo3/{Tuning,UsbPad,Shake,Meter}.class >/dev/null
rm -rf cls/android; rm -f cls/io/github/summers_aaron/halo3/{GameIni,Updates,Release,'Release$Asset'}.class; dalvik-exchange --dex --min-sdk-version=26 --output=classes2.dex cls
# launcher hooks
apktool d -r -f -o s "$in" >/dev/null 2>&1
python3 - <<'P'
d='s/smali/io/github/summers_aaron/halo3/'; T='Lio/github/summers_aaron/halo3/Tuning;->'
f=d+'Halo3LauncherActivity.smali'; s=open(f).read()
def one(s,a,start=0):
    i=s.index(a,start); assert s.find(a,i+1)<0,a; return i
i=one(s,'const-string v2, "Shadow resolution"'); m=s.index('    move-result-object v12\n',i); assert m-i<900
m+=len('    move-result-object v12\n')
s=s[:m]+'\n    invoke-static {v15, v6}, '+T+'add(Landroid/app/Activity;Landroid/widget/LinearLayout;)V\n'+s[m:]
i=one(s,'    const-string v4, "shadow_resolution"')
s=s[:i]+'    invoke-static {}, '+T+'save()V\n\n'+s[i:]
# skipping the intro, and the launcher itself
i=one(s,'const-string v1, "Auto-launch when ready"'); m=s.rindex('    new-instance v5, Landroid/widget/Switch;\n',0,i); assert i-m<200
s=s[:m]+'    invoke-static {v15, v6}, '+T+'addIntro(Landroid/app/Activity;Landroid/widget/LinearLayout;)V\n\n'+s[m:]
def put(a,b):
    global s
    one(s,a); s=s.replace(a,b)
put('const-string v5, "HALO 3"','const-string v5, "Halo 3 - Topher\'s Mod"')
# our page, under the Updates box's last button (v0)
i=one(s,'"Check for updates"'); a='    invoke-virtual {v0, v2}, Landroid/widget/Button;->setEnabled(Z)V\n'; i=s.index(a,i)+len(a)
s=s[:i]+'\n    invoke-static {p0, v0}, '+T+'link(Landroid/app/Activity;Landroid/widget/Button;)V\n'+s[i:]
# the page shrinks to fit
i=s.index('.method private layout()V'); j=s.index('.end method',i); assert s[i:j].count('    return-void\n')==1; k=s.index('    return-void\n',i)
s=s[:k]+'    invoke-static {p0}, '+T+'fit(Landroid/app/Activity;)V\n\n'+s[k:]
# and once Settings is there as well, the order of the boxes and one of our own
i=one(s,'"Open settings"'); a='->action(Landroid/widget/LinearLayout;Ljava/lang/String;ZLjava/lang/Runnable;)Landroid/widget/Button;\n'; i=s.index(a,i)+len(a); assert s[i:].lstrip().startswith(':cond_')
s=s[:i]+'\n    invoke-static {p0}, '+T+'arrange(Landroid/app/Activity;)V\n'+s[i:]
put('"Auto-launch when ready"','"Start the game right away (skip this launcher)"')
put('"Long-press the app icon for Setup & Updates."','"To get back here, long-press the app icon and tap Launcher Settings."')
L='Lio/github/summers_aaron/halo3/Halo3LauncherActivity;->'; B='\n    invoke-static {p0}, '+T+'boot(Landroid/app/Activity;)V\n'
a='    invoke-virtual {p0, p1}, '+L+'startActivity(Landroid/content/Intent;)V\n'; put(a,'    invoke-static {p0, p1}, '+T+'launch(Landroid/app/Activity;Landroid/content/Intent;)V\n')
i=s.index('.method protected onCreate('); a='    invoke-direct {p0}, '+L+'layout()V\n'; i=s.index(a,i)+len(a); assert '.end method' not in s[s.index('.method protected onCreate('):i]; s=s[:i]+B+s[i:]
i=s.index('.method protected onNewIntent('); a='    invoke-virtual {p0, p1}, '+L+'setIntent(Landroid/content/Intent;)V\n'; i=s.index(a,i)+len(a); assert '.end method' not in s[s.index('.method protected onNewIntent('):i]; s=s[:i]+B+s[i:]
open(f,'w').write(s)
# saving the launcher's settings also saves the update address: the original project's gives way to ours
f=d+'Updates.smali'; s=open(f).read()
i=s.index('.method endpoint()'); j=s.index('.end method',i); m=s[i:j]; a='    move-result-object v0\n\n    return-object v0\n'; assert m.count(a)==1
m=m.replace(a,'''    move-result-object v0

    const-string v2, "/summers-aaron/halo-3/"

    invoke-virtual {v0, v2}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z

    move-result v2

    if-eqz v2, :ours

    move-object v0, v1

    :ours
    return-object v0
'''); s=s[:i]+m+s[j:]
open(f,'w').write(s)
f=d+'Halo3GameActivity.smali'; s=open(f).read()
i=one(s,'    invoke-super {p0, p1}, Landroid/app/NativeActivity;->onCreate(')
s=s[:i]+'    invoke-static {p0}, '+T+'start(Landroid/app/Activity;)V\n\n'+s[i:]
assert 'onBackPressed' not in s
s+='''
.method public onBackPressed()V
    .locals 1
    invoke-static {}, %spressed()Z
    move-result v0
    if-nez v0, :done
    invoke-super {p0}, Landroid/app/NativeActivity;->onBackPressed()V
    :done
    return-void
.end method
'''%T
open(f,'w').write(s)
P
apktool b -o rebuilt.apk s >/dev/null 2>&1; unzip -qo rebuilt.apk classes.dex
python3 "$here/patch.py" "$in" u.apk stick.bin hooks.bin classes.dex classes2.dex libhalo3tuning.so more.bin more.txt bots.bin bots.txt
apksigner sign --ks "$ks" --ks-pass env:KEYSTORE_PASS --v1-signing-enabled false --v4-signing-enabled false --min-sdk-version 28 --out "$out" u.apk
