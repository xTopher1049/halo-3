.equ PAD, 0x1362460
.text
start:
 adrp x8, PADSYM
 add x8, x8, #0x460
 ldrsh w10, [x8]
 ldrsh w11, [x8, #2]
 add x12, sp, #0x10
 add x13, x19, #0x34
 mov w14, #4
1: ldrsh w9, [x12], #2
 movi d0, #0
 subs w15, w9, w10
 b.le 2f
 mov w16, #32767
 sub w17, w16, w10
 b 3f
2: adds w15, w9, w10
 b.ge 4f
 mov w16, #-32768
 add w17, w16, w10
3: scvtf d0, w15
 scvtf d1, w16
 scvtf d2, w17
 fmul d0, d0, d1
 fdiv d0, d0, d2
4: fcvtzs w9, d0
 strh w9, [x13], #2
 sub w14, w14, #1
 cmp w14, #2
 csel w10, w11, w10, eq
 cbnz w14, 1b
 b start+(0x9b83dc-0x9b81ec)
