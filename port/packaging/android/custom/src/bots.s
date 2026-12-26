 // The bots' levels, in the place of three functions that nothing in the game calls (0xf95698 to 0xf959cc: the game has them built
 // into their callers). The first four stand at the start of what the lobby's menus ask about its bots: the helper's version when it
 // is loaded, else what stood there. 28 bytes each (BOTS_ORIG, tuning.c).
.macro go n, plain
 adrp x16, pad
 ldr x16, [x16, #0x478]
 cbz x16, \plain
 ldr x16, [x16, #(8*\n)]
 br x16
.endm
.macro hook n, back, first:vararg
 go \n, 1f
1: \first
 b \back
.endm
.globl start, bots_name, bots_next, bots_sway, bots_first
start:
 hook 22, a_f945e4, sub sp, sp, #0x160
 hook 23, a_f95434, str x30, [sp, #-0x40]!
 hook 24, a_f959d0, sub sp, sp, #0x150
 hook 25, a_f95fe0, sub sp, sp, #0xf0
 // In place of `add x3, x9, x8` (0xf9674c), a bot's difficulty in the box for one player: x22 the bot, x0 and x2 are arguments too.
bots_name: go 26, 1f
1: add x3, x9, x8
 ret
 // In place of `ldr w8, [x21, #8]` (0xf969f8), where that box goes on to the next: x21 the bot. The helper's goes on at 0xf96a24.
bots_next: go 27, 1f
1: ldr w8, [x21, #8]
 ret
 // In place of `str s0, [sp, #0x1c0]` (0xfb3650), how far a bot's aim sways: x22 its player, x0 an argument of the call that follows.
bots_sway: go 28, 1f
1: str s0, [sp, #0x1c0]
 ret
 // In place of `mov w8, #2` (0xf8f0e8), the difficulty of all bots as the lobby is first set up: Normal, or the level last chosen.
bots_first: go 29, 1f
1: mov w8, #1
 ret
