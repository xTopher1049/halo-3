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
 // In place of `fadd s0, s9, s0`, the last step of a player's running speed, just before the function returns. x19: the unit.
.globl hook_speed
.hidden hook_speed
hook_speed:
 stp x29, x30, [sp, #-16]!
 mov x29, sp
 fadd s0, s9, s0
 mov x0, x19
 bl sprint_scale
 ldp x29, x30, [sp], #16
 ret
 // In place of `fcvtzs w20, s0`, the wait of a starting sound in ms: only callee-saved registers are live. x20: its tag index.
.globl hook_delay
.hidden hook_delay
hook_delay:
 stp x29, x30, [sp, #-16]!
 mov x29, sp
 mov w0, w20
 bl sound_delay
 mov w20, w0
 ldp x29, x30, [sp], #16
 ret
 // In place of `str wzr, [x25, #0x1f8]`: the vertical part of a character's stick input is cleared. x25: the unit. Floating
 // point registers are in use, so they are left alone. Keeps whether this player sprints (above 0.9: 1) or aims (below -0.9: 2).
.globl hook_clear
.hidden hook_clear
hook_clear:
 ldr w10, [x25, #0x17c]
 cmn w10, #1
 b.eq 1f
 ldr w9, [x25, #0x1f8]
 mov w11, #0x6666
 movk w11, #0x3f66, lsl #16
 and w12, w9, #0x7fffffff
 cmp w12, w11
 cset w12, gt
 lsr w9, w9, #31
 lsl w9, w12, w9
 adrp x11, g_sprints
 add x11, x11, :lo12:g_sprints
 and w10, w10, #15
 strb w9, [x11, w10, uxtw]
1: str wzr, [x25, #0x1f8]
 ret
 // The gun's bob. In place of `blr x8` (0xa064a4), which lays it on: x28 is the player's first-person state, x1, x2, x5 and w6
 // are 0. And in place of `fmul s0, s0, s1` (0xa09bbc), its rate: w25 is the local player; x0 to x3 and x8 are live.
.globl hook_bob
.hidden hook_bob
hook_bob:
 tbz x30, #3, 1f
 mov x1, x28
 mov x2, x8
 b bob
1: adrp x16, g_pace
 add x16, x16, :lo12:g_pace
 and w17, w25, #3
 fmul s0, s0, s1
 ldr s1, [x16, w17, uxtw #2]
 fmul s0, s0, s1
 ret
 // ---- from more.s ----
 // In place of `bl` (0xa06370), which works out the pose of a gun's animation: x0 what plays it, w3 joints, x4 where they go; x28
 // as above.
.globl hook_settle
.hidden hook_settle
hook_settle:
 mov x1, x28
 mov w2, w3
 mov x3, x4
 b settle
 // In place of `ldrb w8, [x28]` (0xa068d8), when all is laid on and before the pose is blended with the one that is kept from
 // before a change of animation (kept as it was shown, so with this in it): x28 as above, x24 the gun's slot, x21 the joints.
.globl hook_pose
.hidden hook_pose
hook_pose:
 stp x29, x30, [sp, #-16]!
 mov x29, sp
 mov x0, x28
 mov x1, x24
 mov x2, x21
 bl finish_pose
 ldp x29, x30, [sp], #16
 ldrb w8, [x28]
 ret
 // In place of `str w8, [x19]` (0x9f2ee8), the scale (1) of the place where a piece of the heads-up display goes: w20 the place, 4
 // is the reticle; w22 the local player; x9 is live.
.globl hook_reticle
.hidden hook_reticle
hook_reticle:
 // The game draws by the lengths of the place's sides and leaves its scale (w8, 1) out, so it is the sides that grow: the first is
 // in x9, on its way there, the second still on the stack. d3 and w0 are in use, x21 is the piece.
 cmp w20, #4
 b.ne 1f
 cmp w22, #3
 b.hi 1f
 stp x29, x30, [sp, #-48]!
 stp x0, x8, [sp, #16]
 str x9, [sp, #32]
 str d3, [sp, #40]
 mov x0, x21 // the piece,
 mov w1, w22
 ldr x2, [sp, #(48+0x110)] // and where the game goes back to from here
 bl reticle_size
 fmov s16, s0
 ldp x0, x8, [sp, #16]
 ldr x9, [sp, #32]
 ldr d3, [sp, #40]
 ldp x29, x30, [sp], #48
 fmov d17, x9
 fmul v17.2s, v17.2s, v16.s[0]
 fmov x9, d17
 ldr d17, [sp, #0x50]
 fmul v17.2s, v17.2s, v16.s[0]
 str d17, [sp, #0x50]
1: str w8, [x19]
 ret
 // In place of `fadd s10, s10, s0` (0xae2f48), a shot's recoil: w26 the local player who sees through the shooter's eyes; w0 and
 // d2 (0) are arguments of the call that follows.
.globl hook_shot
.hidden hook_shot
hook_shot:
 stp x29, x30, [sp, #-16]!
 mov x29, sp
 fadd s0, s10, s0
 mov w0, w26
 bl shot
 fmov s10, s0
 mov w0, w26
 movi d2, #0
 ldp x29, x30, [sp], #16
 ret
 // In place of `fadd s0, s0, s2` (0xae86e0), the least a bullet strays; s1 is the most, and x0 to x5 are arguments too, of the
 // call that follows. The caller keeps the weapon at sp + 0xf8.
.globl hook_spread
.hidden hook_spread
hook_spread:
 ldr x16, [sp, #0xf8]
 stp x29, x30, [sp, #-80]!
 mov x29, sp
 stp x0, x1, [sp, #16]
 stp x2, x3, [sp, #32]
 stp x4, x5, [sp, #48]
 fadd s0, s0, s2
 mov x0, x16
 bl spread
 ldp x0, x1, [sp, #16]
 ldp x2, x3, [sp, #32]
 ldp x4, x5, [sp, #48]
 ldp x29, x30, [sp], #80
 ret
 // In place of `mov w20, w0` (0xae8c6c): w0 is the bullet that was just made, x9 the weapon it came from; x8 and x9 are live.
.globl hook_born
.hidden hook_born
hook_born:
 stp x29, x30, [sp, #-32]!
 mov x29, sp
 stp x8, x9, [sp, #16]
 mov w20, w0
 mov x1, x9
 bl born
 mov w0, w20
 ldp x8, x9, [sp, #16]
 ldp x29, x30, [sp], #32
 ret
 // Before the check whether a piece of armor has been earned (0x9d545c): x0 the player's profile, w1 the piece. Yes when all are unlocked.
.globl hook_unlock
.hidden hook_unlock
hook_unlock:
 stp x29, x30, [sp, #-32]!
 mov x29, sp
 stp x0, x1, [sp, #16]
 bl unlocked
 cbnz w0, 1f
 ldp x0, x1, [sp, #16]
 ldp x29, x30, [sp], #32
 adrp x16, g_unlock
 ldr x16, [x16, :lo12:g_unlock]
 stp x30, x19, [sp, #-0x10]! // what stood there
 br x16
1: ldp x29, x30, [sp], #32
 ret
 // Once a bot in a lobby is set up (more_dress): x19 the bot, w20 its number; w8 to w14 are in use.
.globl hook_dress
.hidden hook_dress
hook_dress:
 stp x29, x30, [sp, #-80]!
 mov x29, sp
 stp x8, x9, [sp, #16]
 stp x10, x11, [sp, #32]
 stp x12, x13, [sp, #48]
 str x14, [sp, #64]
 mov x0, x19
 mov w1, w20
 bl dress
 ldp x8, x9, [sp, #16]
 ldp x10, x11, [sp, #32]
 ldp x12, x13, [sp, #48]
 ldr x14, [sp, #64]
 ldp x29, x30, [sp], #80
 ret
 // The bots' levels (bots.s). The name of a bot's level for the box for one player: x22 the bot, the answer goes in x3; x0 and x2 stay.
.globl hook_name
.hidden hook_name
hook_name:
 stp x29, x30, [sp, #-32]!
 mov x29, sp
 stp x0, x2, [sp, #16]
 mov x0, x22
 bl bot_name
 mov x3, x0
 ldp x0, x2, [sp, #16]
 ldp x29, x30, [sp], #32
 ret
 // The next level for the bot x21, which the game then writes down (0xf96a24): w8 its difficulty, w10 1.
.globl hook_next
.hidden hook_next
hook_next:
 mov x0, x21
 bl bot_next
 mov w8, w0
 mov w10, #1
 adrp x16, g_next
 ldr x16, [x16, :lo12:g_next]
 br x16
 // How far a bot's aim sways: x22 its player, s0 what its difficulty says, x0 an argument of the call that follows.
.globl hook_sway
.hidden hook_sway
hook_sway:
 stp x29, x30, [sp, #-32]!
 mov x29, sp
 str x0, [sp, #16]
 ldr w1, [sp, #(32+0x144)]
 mov x0, x22
 bl bot_sway
 ldr x0, [sp, #16]
 ldp x29, x30, [sp], #32
 str s0, [sp, #0x1c0]
 ret
 // The bots' difficulty at the start, in w8; the game's own registers are not in use there.
.globl hook_first
.hidden hook_first
hook_first:
 stp x29, x30, [sp, #-16]!
 mov x29, sp
 bl bot_first
 mov w8, w0
 ldp x29, x30, [sp], #16
 ret
