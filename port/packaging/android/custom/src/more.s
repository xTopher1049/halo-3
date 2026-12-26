 // More of the same as hooks.s, in the place of a function that nothing in the game calls or points to (0x7be95c). Each stands in
 // for one instruction, reached by bl: it jumps to the helper's version when that is loaded, else does what stood there.
.macro go n, plain
 adrp x16, pad
 ldr x16, [x16, #0x478]
 cbz x16, \plain
 ldr x16, [x16, #(8*\n)]
 br x16
.endm
.globl more_rumble, more_settle, more_pose, more_reticle, more_shot, more_spread, more_born, more_range, more_cone, more_choice, more_center, more_dress, more_unlock
 // In place of the call to 0x116ac30 (0x11a271c): (player, strong motor, weak motor), which only says whether there is a controller.
more_rumble: go 19, 1f
1: b rumble_plain
more_settle: go 13, 1f
1: b frame
more_pose: go 14, 1f
1: ldrb w8, [x28]
 ret
more_reticle: go 15, 1f
1: str w8, [x19]
 ret
more_shot: go 16, 1f
1: fadd s10, s10, s0
 ret
more_spread: go 17, 1f
1: fadd s0, s0, s2
 ret
more_born: go 18, 1f
1: mov w20, w0
 ret
 // A bullet fired in the sights carries a mark, bit 30 of its flags, that only the helper sets (born, tuning.c).
 // In place of `ldr s4, [x26, #0x118]` (0xad3bc0), how far a bullet goes: 30% further. x24 is the bullet; s3 is about to be set.
more_range: ldr w16, [x24, #0x160]
 ldr s4, [x26, #0x118]
 tbz w16, #30, 1f
 mov w16, #0x6666
 movk w16, #0x3fa6, lsl #16 // 1.3
 fmov s3, w16
 fmul s4, s4, s3
1: ret
 // In place of `ldp s2, s1, [x26, #4]` (0xad9ff8), the cone of the Shotgun's and the Mauler's pellets, its half angle in s1: 30%
 // narrower. x21 is the bullet; a call follows, so s3 is free.
more_cone: ldr w16, [x21, #0x160]
 ldp s2, s1, [x26, #4]
 tbz w16, #30, 1f
 mov w16, #0x3333
 movk w16, #0x3f33, lsl #16 // 0.7
 fmov s3, w16
 fmul s1, s1, s3
1: ret
 // In place of `ldrsh w1, [x8, #0x24]` (0xa24c98), where a dialog starts: x0 is the dialog. On Yes, the first, for "Really exit?",
 // End Game (multiplayer), Save and Quit, and End Game (co-op). Reached by b, since the function keeps nothing of x30.
more_choice: ldrsh w1, [x8, #0x24]
 ldr w16, [x0, #0x1bb8]
 sub w16, w16, #0x30, lsl #12
 sub w17, w16, #0x0f
 cbz w17, 1f
 sub w17, w16, #0x14
 cbz w17, 1f
 sub w17, w16, #0x30
 cbz w17, 1f
 sub w17, w16, #0x33
 cbnz w17, 2f
1: mov w1, wzr
2: b choice_back
 // In place of `ldr s0, [x8, #0x1c]` (0x8261b0), how far below the middle the first person view has the crosshair: none of it when
 // it is to be centered. s1 is free.
more_center: ldr s0, [x8, #0x1c]
 adrp x16, pad
 ldr s1, [x16, #0x470]
 fmul s0, s0, s1
 ret
 // In place of `strh wzr, [x19, #0x3c]` (0xf9388c), the end of a lobby bot's name tag: x19 the bot, w20 its number.
more_dress: strh wzr, [x19, #0x3c]
 go 21, 1f
1: ret
 // In place of the first instruction of the check whether a piece of armor has been earned (0x9d545c), reached by b.
more_unlock: go 20, unlock_plain
unlock_plain: stp x30, x19, [sp, #-0x10]!
 b unlock_back
