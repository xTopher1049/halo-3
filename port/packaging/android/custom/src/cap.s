.text
 // In place of `fminnm s0, s0, s14` (a single sound's 0 dB cap). x27: the playing sound; its tag index is at +0xc.
.globl hook_cap
.hidden hook_cap
hook_cap:
 stp x29, x30, [sp, #-192]!
 mov x29, sp
 stp x0, x1, [sp, #16]
 stp x2, x3, [sp, #32]
 stp x4, x5, [sp, #48]
 stp x6, x7, [sp, #64]
 stp x8, x9, [sp, #80]
 stp x10, x11, [sp, #96]
 stp x12, x13, [sp, #112]
 stp x14, x15, [sp, #128]
 stp x16, x17, [sp, #144]
 mrs x9, nzcv
 str x9, [sp, #160]
 mov x0, x27
 fminnm s0, s0, s14
 bl boosted
 ldr x9, [sp, #160]
 msr nzcv, x9
 ldp x0, x1, [sp, #16]
 ldp x2, x3, [sp, #32]
 ldp x4, x5, [sp, #48]
 ldp x6, x7, [sp, #64]
 ldp x8, x9, [sp, #80]
 ldp x10, x11, [sp, #96]
 ldp x12, x13, [sp, #112]
 ldp x14, x15, [sp, #128]
 ldp x16, x17, [sp, #144]
 ldp x29, x30, [sp], #192
 ret
 // In place of `str s0, [sp, #0x60]` (a looping sound's volume), right after a call: only x8 is live. x19: the sound.
.globl hook_loop
.hidden hook_loop
hook_loop:
 stp x29, x30, [sp, #-32]!
 mov x29, sp
 str x8, [sp, #16]
 mov x0, x19
 bl boosted
 ldr x8, [sp, #16]
 ldp x29, x30, [sp], #32
 str s0, [sp, #0x60]
 ret
 // In place of `cmp w24, #1` in Game Controls' left/right handling. w0: whether the row has a name, [sp, #0x14]:
 // the name, w27: the event, w24: whether it was handled as the rumble row.
.globl hook_tab
.hidden hook_tab
hook_tab:
 stp x29, x30, [sp, #-16]!
 mov x29, sp
 mov w2, w27
 mov w1, w0
 ldr w0, [sp, #(16+0x14)]
 bl tab_pressed
 ldp x29, x30, [sp], #16
 cbz w0, 1f
 mov w24, #1
 cmp w24, #0
 ret
1: cmp w24, #1
 ret
 // In place of `ldr w19, [x26]` near the end of a player's input update, where only callee-saved registers are live.
 // x26: the player's control state, w22: the game tick, w28: the local player.
.globl hook_fire
.hidden hook_fire
hook_fire:
 stp x29, x30, [sp, #-16]!
 mov x29, sp
 mov x0, x26
 mov w1, w22
 mov w2, w28
 bl limit_fire
 ldp x29, x30, [sp], #16
 ldr w19, [x26]
 ret
 // In place of `ldr w8, [x21, #0x1980]`, after a playing voice (x21) mixed its 256 samples: only d0 is live.
.globl hook_mix
.hidden hook_mix
hook_mix:
 stp x29, x30, [sp, #-32]!
 mov x29, sp
 str d0, [sp, #16]
 mov x0, x21
 bl shape_voice
 ldr d0, [sp, #16]
 ldp x29, x30, [sp], #32
 ldr w8, [x21, #0x1980]
 ret
 // In place of `ldrsw x10, [x19, #0x1044]`, where a light is about to go into a view's list (x19). x8: the light, x9: its
 // definition, d1, s0: its color, [sp]: its scale. x10: how many the list has; 16, full, when ours went in instead.
.globl hook_simple
.hidden hook_simple
hook_simple:
 stp x29, x30, [sp, #-64]!
 mov x29, sp
 stp x8, x9, [sp, #16]
 stp d0, d1, [sp, #32]
 mov x0, x8
 mov x1, x9
 mov x2, x19
 ldr s0, [sp, #64]
 bl simple_light
 ldp x8, x9, [sp, #16]
 ldp d0, d1, [sp, #32]
 ldrsw x10, [x19, #0x1044]
 cbz w0, 1f
 mov w10, #16
1: ldp x29, x30, [sp], #64
 ret
