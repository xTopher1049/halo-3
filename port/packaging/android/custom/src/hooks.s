 // Entry hooks. Each stub jumps to the helper's version when it is loaded, else runs the original.
.macro go n, plain
 adrp x16, pad
 ldr x16, [x16, #0x478]
 cbz x16, \plain
 ldr x16, [x16, #(8*\n)]
 br x16
.endm
.macro hook n, first:vararg
stub_\n: go \n, orig_\n
orig_\n:
 \first
 b f\n+4
.endm
.globl stub_0, stub_1, stub_2, stub_loop, stub_cap, stub_tab, stub_fire, stub_mix, stub_simple, stub_speed, stub_delay, stub_clear, stub_bob
 hook 0, str x18, [sp, #-0x10]!
 hook 1, stp x29, x30, [sp, #-0x70]!
 hook 2, stp x29, x30, [sp, #-0x60]!
 // Each of these stands in for one instruction, reached by bl.
stub_loop: go 3, 1f
1: str s0, [sp, #0x60]
 ret
stub_cap: go 4, 1f
1: fminnm s0, s0, s14
 ret
stub_tab: go 5, 1f
1: cmp w24, #1
 ret
stub_fire: go 6, 1f
1: ldr w19, [x26]
 ret
stub_mix: go 7, 1f
1: ldr w8, [x21, #0x1980]
 ret
stub_simple: go 8, 1f
1: ldrsw x10, [x19, #0x1044]
 ret
stub_speed: go 9, 1f
1: fadd s0, s9, s0
 ret
stub_delay: go 10, 1f
1: fcvtzs w20, s0
 ret
stub_clear: go 11, 1f
1: str wzr, [x25, #0x1f8]
 ret
 // Two places, told apart by where the call came from (0xa064a4 or 0xa09bbc).
stub_bob: go 12, 1f
1: tbz x30, #3, 2f
 br x8
2: fmul s0, s0, s1
 ret
