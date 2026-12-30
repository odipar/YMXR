; YMXR_prg.S - the program stub. A tool puts this in front of an SNDH file to
; make a TOS program (doc/BINARIES.md). It runs at any address, and the SNDH
; file begins after its last byte.
;
; The tool fills in this descriptor:
;
;   +4   'YMXT'
;   +8   the version of the descriptor, 8
;   +10  the number of subtunes, a word
;   +12  flags, a word:
;          bit 0  0
;          bit 1  play only from the VBL. On a display that is not colour at
;                 50 Hz, the program ends with a message
;          bit 2  play from the VBL on a colour display at 50 Hz
;          If both are clear, or with bit 2 on another display, the program
;          plays from the frame timer at the rate below
;          bit 3  the core is buffered (see below)
;          bit 4  the frame timer, which no effect of the set uses: clear for
;                 Timer C, set for Timer D
;          bit 5  with bit 1: paint bands for each call of play, from the HBL
;                 (see below)
;          bit 6  print the details of each subtune (see below)
;          bit 7  the subtunes have different rates: the data of the program
;                 has the clock of each of them (see below)
;   +14  the rate, a word: rows a second
;   +16  the number of rows to play, a long, or 0 to play until a key
;   +20  the offset of the core from the first byte of the SNDH file, a long
;   +24  the prescaler, a word: 1 to 7, as in TCDCR
;   +26  the count of the timer, a word: 1 to 255, or 0 for 256, as the MFP
;        has it
;   +28  the rate of the timer, a word: the number of ticks in a second
;   +30  with bit 3, the size of the ring in bytes, a long
;   +34  with bit 3, the length of a frame of the frame timer in MFP cycles,
;        a long
;   +38  the zero bytes at the end of the SNDH file that the program file
;        leaves out, a long. The BSS has them (main)
;   With bit 7, each start of a subtune writes bit 4 of the flags, and the
;   fields at +14, +24, +26, +28 and +34.
;
; What the program does: it saves the state of the machine under Supexec: the
; vectors of the VBL, the HBL and the four timers, the palette, the enable,
; mask and control registers of the MFP, the count of Timer D, conterm and the
; video base (BINARIES.md 4.6). It switches off the interrupts of the MFP
; except those of the serial port, and stops every timer except Timer D, which
; is the speed of that port. Then it calls the init of the core, and plays the
; rows from the VBL or the frame timer. SPACE or ESC ends the program, and so
; does the end of the number of rows at +16. It then restores the state. Timer
; C gets the count 192, that of the 200 Hz of the system, because a read of
; that register returns the current count and not the value it starts from.
;
; The serial port goes on under a tune: TOS receives and sends its bytes in
; its interrupts. A subtune that uses Timer D changes the speed, so these
; interrupts are masked until the next subtune (serial below). The same is so
; if Timer D is the frame timer.
;
; The program calls the init, exit and play of the core (BINARIES.md 2.2), and
; not the entries of the SNDH file. In a file with different rates those are
; for a host that has one clock for every subtune (BINARIES.md 3.4).
;
; With bit 7, the data of the program begins with an entry of CLOCK bytes for
; each subtune: its rate, a word of which bit 4 is that of the flags, the
; prescaler, the count and the ticks, all words, and the length of a frame, a
; long. A start copies the entry into the descriptor. Each subtune then plays
; at its rate, as in a program with that subtune alone (BINARIES.md 4.15).
;
; The end of a tune does not end the program. In a set the next subtune
; begins. A single tune goes quiet, and the program waits for a key. A number
; selects a subtune, and in a set the row after the banner lists the keys.
; Each row has fewer than forty columns. The address of the SNDH file is
; printed first, so that a trace can be compared with the addresses of the
; core (the rig, 68k/test/emu/test_ymxr.py, -hatari).
;
; The keyboard: its interrupt is off, so a byte from the IKBD waits in its
; ACIA. The main loop calls the routine of TOS for it, ikbdsys in Kbdvbase,
; outside an interrupt, so that it does not delay a tick. TOS then reads every
; byte. These are also the release of a key, which ends its repeat or Shift,
; and the reports of the mouse or a joystick. The main loop reads the pressed
; keys from the BIOS, one in each pass, until its buffer is empty.
;
; The mouse is switched off in the keyboard chip while the program runs. At
; the end it is set to report its movements again. Before that, TOS reads the
; bytes of the keyboard and of the MIDI port, because both share one input of
; the MFP.
;
; The VBL handler of TOS deselects the floppy drives when the motor has
; stopped. That handler is replaced, so the main loop does this.
;
; With bit 3, the core of the SNDH file is buffered (BINARIES.md 2.12). The
; ring is in the BSS of the program. The tool makes that two bytes larger than
; the ring, so that the ring can begin at an even address. The data of the
; program has a word for each subtune, its G (BINARIES.md 4.11), after the
; clocks. Before each init, the program writes into the header of the ring the
; length of a frame of its clock and the G of the subtune. That length is the
; 49,100.24 MFP cycles of a PAL VBL, or the length at +34. It passes the
; header to init with 'YMXR', and init returns the address of advance. The
; program calls that before the first tick to fill the ring, and again in its
; main loop to keep the ring ahead of play.
;
; With bit 5, the HBL plays the frame. The VBL aims the HBL vector at hbl, and
; lowers the interrupt mask of the code to which it returns to 1. At the first
; line where the counter of the video address changes, hbl makes the
; background red and plays the frame at the level of the VBL. Then it makes
; the background yellow for 2V lines, where V is the bar column of the row of
; that frame (SPEC.md 1.13), or 0 if the subtune does not have one. The last
; of these lines restores the background, the HBL vector that the program
; found, and mask 3. With a buffered core, the main loop calls advance for one
; frame at a time, and first writes the V of that frame after the ring. There
; is a byte there for each 32 bytes of the ring, and the offset of the slot
; selects it.
;
; With bit 6, the data of the program ends with the details of each subtune
; (BINARIES.md 4.13). They begin at the first even address after the Gs: a
; long for each subtune, which is the offset of its text from the first long,
; and then the texts. A text has a line feed between two paragraphs, and a
; zero byte at the end. A paragraph can begin with a label, between two bytes
; of 1. Its other rows are then indented by the width of the label. A label
; and the keys of the pages are in colour 1, red, and the playing line is in
; colour 2, green. Other text is white on black. The program sets a
; separate palette while it runs (dark).
;
; It wraps a text between words. If every text of the set fits in the rows
; under the playing line, it is written there. If one is longer, the texts are
; on pages. These are screens in the memory after the BSS. DOWN shows the
; first page and then the next ones, and UP goes back, and from the first page
; to the list. When a subtune is selected, its pages are written after the
; exit of the previous subtune and before its init. While the tune plays, a
; page is then shown by writing the two bytes of the video base. Every row
; begins with the address of the cursor and ends before the last column, so a
; screen never scrolls.

GEMDOS          equ     1
BIOS            equ     13
XBIOS           equ     14
Bconstat        equ     1
Bconin          equ     2
Bconout         equ     3
CON             equ     2                       ; the BIOS's device of keys
Kbdvbase        equ     34
MIDISYS         equ     28                      ; its vectors of the MIDI port
IKBDSYS         equ     32                      ; and of the keyboard
conterm         equ     $484                    ; bit 0 the key click
Getrez          equ     4
v_bas_ad        equ     $44E                    ; the screen TOS writes
VIDEO           equ     $FFFF8201               ; the screen shown: bits 16 to
                                                ; 23 of its address. Two bytes
                                                ; further, bits 8 to 15
Cconws          equ     9
Crawcin         equ     7
Pterm0          equ     0
Supexec         equ     38
P_DBASE         equ     16                      ; the basepage's data address
P_DLEN          equ     20                      ; and its bytes
P_BBASE         equ     24                      ; the basepage's BSS address
P_BLEN          equ     28                      ; and its bytes
; A PAL VBL in MFP cycles: the 160,256 CPU cycles of a frame, times 2,457,600
; and divided by the 8,021,247 CPU cycles of a second. That is 49,100.24,
; here 49,100 and 15,729/65,536.
PAL_VBL         equ     49100
PAL_VBLF        equ     15729
VBL             equ     $70
HBL             equ     $68
; The interrupts of the serial port, in the enable and mask registers A and B
; of the MFP: an error and the end of a byte that is sent, an error and a full
; buffer of the receiver, and the lines RI, DCD and CTS. TIMERS_A and TIMERS_B
; are the bits of the four timers.
SERIAL_A        equ     %01011110
SERIAL_B        equ     %00000110
TIMERS_A        equ     %00100001
TIMERS_B        equ     %00110000
SAV_IMRA        equ     28                      ; in saved: IMRA, with IMRB
SAV_TCDCR       equ     32                      ; after it, and TCDCR

BEAM            equ     $FFFF8209               ; the video address counter's
                                                ; low byte
COLOUR          equ     $FFFF8240               ; the background, the first
                                                ; of the palette's 16 words
INK             equ     $777                    ; the text, on black
INK_LABEL       equ     $733                    ; a label and a page's keys
INK_PLAYS       equ     $070                    ; the playing line
BAND_PLAY       equ     $700                    ; red, the play call
BAND_BAR        equ     $330                    ; dark yellow, V of the row,
                                                ; under text in INK
BAR_SHIFT       equ     5                       ; a byte of V for each 32
                                                ; bytes of the ring
SPACE           equ     $39
ESC             equ     $01
LEFT            equ     $4B
RIGHT           equ     $4D
UP              equ     $48
DOWN            equ     $50

; The size of the buffer in which a line is made. The longest line is the
; playing line of eighty columns with the name under it: 13 and 79 characters,
; the bytes for two positions and two colours, and a zero byte, 107 bytes.
LINE_WIDE       equ     128

; The number of rows of the screen. It is twenty-five in every resolution.
SCREEN_ROWS     equ     25

; The number of rows for the list of subtunes. The others are for the banner,
; the header, the playing line and the name under it. A larger set gets two
; columns or more, so that every entry stays on the screen.
LIST_ROWS       equ     18

; The first row of the list, after the banner and the header, and the row of
; the playing line for a single tune, after the banner.
LIST_AT         equ     3
ALONE_AT        equ     1

; A page: its size in bytes, a multiple of 256 because that is the unit of the
; video base; the first row of its text, after the playing line and the name;
; the row of its keys; and the row before which its text ends.
PAGE            equ     32000
PAGE_AT         equ     3
KEYS_AT         equ     SCREEN_ROWS-1
PAGE_END        equ     KEYS_AT-1

; The byte before and after a label in the details.
LABEL           equ     1

; The number of bytes for the clock of a subtune in the data (bit 7).
CLOCK           equ     14

; The number of bytes under the initial stack pointer that the pages leave
; free for the stack.
STACK           equ     4096

; The columns of a row that the name under the playing line cannot use: the
; two spaces before it, and the last column, which would make the cursor wrap.
SAYING_LESS     equ     3

stub:           bra.w   main
                dc.b    'YMXT'
                dc.w    8
subtunes:       dc.w    1
flags:          dc.w    0
rate:           dc.w    50
rows:           dc.l    0
core:           dc.l    0
prescaler:      dc.w    5                       ; TCDCR's nibble, the divisor 64
counted:        dc.w    192                     ; the count, 0 for 256
ticked:         dc.w    200                     ; the timer's rate, a row a
                                                ; count of it
ring:           dc.l    0                       ; the ring's bytes, flag bit 3
length:         dc.l    0                       ; the frame timer's frame,
                                                ; flag bit 3
zeros:          dc.l    0                       ; the zero bytes at the end of
                                                ; the SNDH file that the
                                                ; program file leaves out

main:           lea     sndh(pc),a1             ; the entries of the core
                adda.l  core(pc),a1
                lea     entries(pc),a0
                move.l  a1,(a0)
; The file leaves out the zero bytes at the end of the SNDH file, and has them
; as BSS. The data move up by that number, from the last byte to the first, and
; the longs below them become 0: the number is a multiple of 4, and the text is
; even. The memory is then that of a file with all bytes: the SNDH file, the
; data, and the ring.
                movea.l 4(sp),a0                ; the basepage
                movea.l P_DBASE(a0),a1
                movea.l a1,a2
                adda.l  P_DLEN(a0),a2           ; the end of the data
                movea.l a2,a3
                adda.l  zeros(pc),a3
                moveq   #3,d1                   ; bytes until a multiple of 4
                and.l   P_DLEN(a0),d1           ; is left, then longs
                bra.s   .rest
.byte:          move.b  -(a2),-(a3)
.rest:          dbra    d1,.byte
                bra.s   .moved
.move:          move.l  -(a2),-(a3)
.moved:         cmpa.l  a1,a2
                bne.s   .move
                move.l  a3,d0                   ; the data: with bit 7 a clock
                bra.s   .cleared                ; a subtune,
.clear:         clr.l   -(a3)
.cleared:       cmpa.l  a1,a3
                bne.s   .clear
                lea     clocks(pc),a1
                move.l  d0,(a1)
                moveq   #0,d1
                move.w  subtunes(pc),d1
                btst    #7,flags+1(pc)
                beq.s   .one_clock
                moveq   #CLOCK,d2
                mulu    d1,d2
                add.l   d2,d0
.one_clock:     lea     gs(pc),a1               ; with bit 3 a G a subtune,
                move.l  d0,(a1)
                btst    #6,flags+1(pc)
                beq.s   .plain
                btst    #3,flags+1(pc)          ; and the details, on an even
                beq.s   .past_gs                ; address
                add.l   d1,d1
                add.l   d1,d0
.past_gs:       addq.l  #1,d0
                and.b   #$FE,d0
                lea     details(pc),a1
                move.l  d0,(a1)
                move.l  P_BBASE(a0),d0          ; the pages, after the BSS
                add.l   P_BLEN(a0),d0
                add.l   #255,d0
                clr.b   d0
                lea     pages_at(pc),a1
                move.l  d0,(a1)
.plain:         move.l  P_BBASE(a0),d0          ; the ring, on an even address
                add.l   zeros(pc),d0
                addq.l  #1,d0
                and.b   #$FE,d0
                lea     ring_head(pc),a0
                move.l  d0,(a0)+
                move.l  ring(pc),(a0)
                move.w  #Kbdvbase,-(sp)         ; TOS's keyboard vectors
                trap    #XBIOS
                addq.l  #2,sp
                lea     vectors(pc),a0
                move.l  d0,(a0)
                move.w  #Getrez,-(sp)           ; forty columns in low
                trap    #XBIOS                  ; resolution, eighty in the
                addq.l  #2,sp                   ; other two
                lea     resolution(pc),a0
                move.w  d0,(a0)
                moveq   #80,d1
                tst.w   d0
                bne.s   .wide
                moveq   #40,d1
.wide:          lea     wide(pc),a0
                move.w  d1,(a0)
                pea     clear(pc)               ; the desktop's pixels away,
                move.w  #Cconws,-(sp)           ; so the banner, the list and
                trap    #GEMDOS                 ; the monitor's bars are read
                addq.l  #6,sp                   ; against an empty screen
                pea     dark(pc)
                move.w  #Supexec,-(sp)
                trap    #XBIOS
                addq.l  #6,sp
                lea     hex(pc),a0
                lea     sndh(pc),a1
                lea     digits(pc),a2
                move.l  a1,d0
                moveq   #7,d1
.digit:         rol.l   #4,d0
                move.b  d0,d2
                and.w   #15,d2
                move.b  (a2,d2.w),(a0)+
                dbra    d1,.digit
                pea     text(pc)
                move.w  #Cconws,-(sp)
                trap    #GEMDOS
                addq.l  #6,sp
; A program that only plays from the VBL needs a display with the rate of its
; rows. On another one, it prints what it needs, waits for a key and ends.
                btst    #1,flags+1(pc)
                beq.s   .shows
                pea     clock(pc)               ; the shifter is read in
                move.w  #Supexec,-(sp)          ; supervisor mode
                trap    #XBIOS
                addq.l  #6,sp
                move.b  vbled(pc),d0
                bne.s   .shows
                pea     needs(pc)
                move.w  #Cconws,-(sp)
                trap    #GEMDOS
                addq.l  #6,sp
                move.w  #Crawcin,-(sp)
                trap    #GEMDOS
                addq.l  #2,sp
                bra.w   .out
.shows:
; Prints the list of the set: for each subtune its number, and its name from
; the '!#SN' tag of the SNDH file (BINARIES.md 3). A single tune does not have
; a list, because the banner has its name.
;
; A column has at most LIST_ROWS entries, so a longer set gets as many columns
; as it needs, and every entry is on the screen. The width of a column is that
; of the screen divided by their number. The entries go down one column, and
; then continue in the next.
                move.w  subtunes(pc),d0
                cmp.w   #1,d0
                bls.w   .alone
                pea     picks(pc)
                move.w  #Cconws,-(sp)
                trap    #GEMDOS
                addq.l  #6,sp
                moveq   #0,d0
                move.w  subtunes(pc),d0
                subq.w  #1,d0                   ; two subtunes or more here
                move.l  d0,d1
                divu.w  #LIST_ROWS,d1
                andi.l  #$FFFF,d1
                addq.w  #1,d1
                move.w  d1,d7                   ; the columns
                move.l  d0,d1
                divu.w  d7,d1
                andi.l  #$FFFF,d1
                addq.w  #1,d1
                move.w  d1,d6                   ; the rows
                moveq   #0,d1
                move.w  wide(pc),d1
                divu.w  d7,d1
                andi.l  #$FFFF,d1
                move.w  d1,d5                   ; a column's width
                moveq   #0,d4
.row:           lea     line(pc),a1
                moveq   #0,d3
.col:           moveq   #0,d0
                move.w  d3,d0
                mulu.w  d6,d0
                add.w   d4,d0                   ; the subtune this cell names
                cmp.w   subtunes(pc),d0
                bcc.s   .past
                bsr     entry
.past:          addq.w  #1,d3
                cmp.w   d7,d3
                bcs.s   .col
; Removes the spaces at the end of the last column, because a row that fills
; the screen would move the cursor to the next one.
.trim:          lea     line(pc),a0
                cmpa.l  a0,a1
                bls.s   .ends
                cmpi.b  #' ',-1(a1)
                bne.s   .ends
                subq.l  #1,a1
                bra.s   .trim
.ends:          move.b  #13,(a1)+
                move.b  #10,(a1)+
                clr.b   (a1)
                pea     line(pc)
                move.w  #Cconws,-(sp)
                trap    #GEMDOS
                addq.l  #6,sp
                addq.w  #1,d4
                cmp.w   d6,d4
                bcs.s   .row
                addq.w  #LIST_AT,d6             ; the row after the list
                lea     said_row(pc),a0
                move.w  d6,(a0)
.alone:         move.l  details(pc),d0
                beq.s   .plays
                bsr     arranged
.plays:         pea     play(pc)
                move.w  #Supexec,-(sp)
                trap    #XBIOS
                addq.l  #6,sp
.out:           pea     light(pc)
                move.w  #Supexec,-(sp)
                trap    #XBIOS
                addq.l  #6,sp
                clr.w   -(sp)
                trap    #GEMDOS

; dark: saves the palette, and sets the colours of the screen: black, INK,
; INK_LABEL and INK_PLAYS. Runs under Supexec. Text is colour 3 in medium
; resolution and 15 in low. In high resolution, bit 0 of the first word
; selects the background, and 0 is white text on black.
dark:           lea     COLOUR.w,a0
                lea     palette(pc),a1
                bsr.s   sixteen
                move.l  #INK_LABEL,COLOUR.w
                move.l  #INK_PLAYS<<16|INK,COLOUR+4.w
                move.w  #INK,COLOUR+30.w
                rts

; light: restores the palette. Runs under Supexec.
light:          lea     palette(pc),a0
                lea     COLOUR.w,a1
sixteen:        moveq   #7,d0
.two:           move.l  (a0)+,(a1)+
                dbra    d0,.two
                rts

; arranged: selects the place of the details (BINARIES.md 4.13). Every register
; is clobbered.
;
; Normally they begin on the row after the name of the playing subtune, with
; an empty row between them if three rows or more are left after it. If a text
; of the set does not fit there, the texts are on pages. That needs one of the
; three resolutions of the ST. There are as many pages as fit in the memory
; from pages_at to the stack. If not even one fits, a text under the list ends
; with three points. A single tune begins on its first page.
arranged:       move.w  said_row(pc),d6
                addq.w  #2,d6
                cmp.w   #SCREEN_ROWS-4,d6
                bhi.s   .under
                addq.w  #1,d6
.under:         lea     under(pc),a0
                move.w  d6,(a0)
                neg.w   d6
                add.w   #SCREEN_ROWS,d6         ; the rows of a text there
                move.w  subtunes(pc),d5
.subtune:       move.w  d5,d0
                bsr     origin
                move.w  wide(pc),d3
                subq.w  #1,d3
                move.w  d6,d7
                bra.s   .rows
.row:           lea     line(pc),a1
                bsr     wrapped
.rows:          tst.b   (a0)
                dbeq    d7,.row
                tst.b   (a0)
                bne.s   .longer
                subq.w  #1,d5
                bne.s   .subtune
                bra.s   .out
.longer:        move.w  resolution(pc),d0
                cmp.w   #2,d0
                bhi.s   .out
                lea     -STACK(sp),a0
                move.l  a0,d0
                sub.l   pages_at(pc),d0
                bcs.s   .out
                divu.w  #PAGE,d0
                lea     room(pc),a0
                move.w  d0,(a0)
                beq.s   .out
                lea     turns(pc),a1            ; DOWN, on the row of the
                move.w  subtunes(pc),d0         ; list's keys
                cmp.w   #1,d0
                bhi.s   .listed
                lea     page(pc),a0
                move.w  #1,(a0)
                lea     turns_one(pc),a1
.listed:        move.l  a1,-(sp)
                move.w  #Cconws,-(sp)
                trap    #GEMDOS
                addq.l  #6,sp
.out:           rts

; play: the main program, under Supexec. It saves the state of the machine,
; stops the interrupts and the timers of the MFP except those of the serial
; port, and starts the first subtune. It reads the keys until the program has
; to end, and then restores the state.
play:
                move.w  sr,-(sp)
                move.w  #$2700,sr
                lea     saved(pc),a5
                move.l  VBL.w,(a5)+
                move.l  HBL.w,(a5)+
                move.w  COLOUR.w,(a5)+
                move.l  $134.w,(a5)+
                move.l  $120.w,(a5)+
                move.l  $114.w,(a5)+
                move.l  $110.w,(a5)+
                move.b  $FFFFFA07.w,(a5)+
                move.b  $FFFFFA09.w,(a5)+
                move.b  $FFFFFA13.w,(a5)+
                move.b  $FFFFFA15.w,(a5)+
                move.b  $FFFFFA19.w,(a5)+
                move.b  $FFFFFA1B.w,(a5)+
                move.b  $FFFFFA1D.w,(a5)+
                move.b  conterm.w,(a5)+
                move.b  VIDEO.w,(a5)+
                move.b  VIDEO+2.w,(a5)+
; The data register of a timer that runs reads as the count down, so the
; largest value is the count with which TOS sets the serial port. It is the
; largest one if 32 times as many reads do not return a larger one, as in the
; init of the core (YMXR_sndh.S). In the comparison a value is one less, so
; that 0, for 256, is the largest.
                lea     $FFFFFA25.w,a0
                moveq   #0,d2
.larger:        move.b  d2,d1
                moveq   #0,d0
                move.b  d1,d0
                addq.w  #1,d0
                lsl.w   #5,d0
.again:         move.b  (a0),d2
                subq.b  #1,d2
                cmp.b   d2,d1
                dbcs    d0,.again
                bcs.s   .larger
                addq.b  #1,d1
                lea     baud(pc),a0
                move.b  d1,(a0)
                moveq   #SERIAL_A,d0
                and.b   d0,$FFFFFA07.w
                clr.b   $FFFFFA19.w
                clr.b   $FFFFFA1B.w
                bsr     serial
                bclr    #0,conterm.w            ; the click is a sound of the
                moveq   #$12,d0                 ; YM2149; and the mouse off
                bsr     ikbd
.before:        bsr     pressed                 ; the keys pressed before the
                bne.s   .before                 ; tune are dropped
                moveq   #1,d0
                bsr     select
.wait:          bsr     fill
                bsr     parked
                lea     unread(pc),a0
                btst    #0,$FFFFFC00.w
                beq.s   .none
                bsr     heard
                st      (a0)
.none:          tst.b   (a0)
                beq.w   .read
                bsr     pressed
                bne.s   .key
                clr.b   (a0)
                bra.w   .read
.key:           cmp.b   #SPACE,d0
                beq.w   .stop
                cmp.b   #ESC,d0
                beq.w   .stop
                cmp.b   #LEFT,d0
                beq.s   .back
                cmp.b   #RIGHT,d0
                beq.s   .on
                cmp.b   #UP,d0
                beq.s   .up
                cmp.b   #DOWN,d0
                beq.s   .down
                subq.b  #1,d0                   ; 1 to 9 are $02 to $0A,
                beq.w   .read                   ; and 0 is $0B
                cmp.b   #10,d0
                bhi.w   .read
                cmp.b   #10,d0
                bne.s   .typed
                moveq   #0,d0
.typed:         bsr     typed
                bra.w   .read
; If the program has pages, UP and DOWN go to another one. Otherwise they do
; the same as LEFT and RIGHT.
.up:            move.w  room(pc),d0
                beq.s   .back
                move.w  page(pc),d0
                subq.w  #1,d0
                bra.s   .turn
.down:          move.w  room(pc),d0
                beq.s   .on
                move.w  page(pc),d0
                addq.w  #1,d0
.turn:          bsr     turned
                bra.s   .read
; The arrows go to the previous and the next subtune, and from one end of the
; set to the other. They also reach the subtunes for which one digit is not
; enough.
.back:          move.w  playing(pc),d0
                subq.w  #1,d0
                bne.s   .pick
                move.w  subtunes(pc),d0
                bra.s   .pick
.on:            move.w  playing(pc),d0
                addq.w  #1,d0
                cmp.w   subtunes(pc),d0
                bls.s   .pick
                moveq   #1,d0
.pick:          lea     pending(pc),a0          ; an arrow drops a number
                clr.l   (a0)                    ; half typed, and its pause
                bsr     select
.read:          move.w  pending(pc),d0          ; a number typed, and the
                beq.s   .idle                   ; pause after it run out
                move.w  waiting(pc),d0
                bne.s   .idle
                bsr     take
.idle:          move.b  over(pc),d0             ; the tune played its last
                beq.s   .running                ; row and repeats to none
                lea     over(pc),a0
                clr.b   (a0)
                move.w  playing(pc),d0
                addq.w  #1,d0
                cmp.w   subtunes(pc),d0
                bls.s   .next
                moveq   #1,d0                   ; the last ends at the first
.next:          bsr     select
.running:       move.b  done(pc),d0
                beq.w   .wait
.stop:          move.w  #$2700,sr
                movea.l entries(pc),a0
                jsr     4(a0)                   ; exit
                bsr     drained                 ; before the mouse is on
                moveq   #8,d0                   ; the mouse on, reporting
                bsr     ikbd                    ; where it moves, as it was
                lea     saved(pc),a5
                move.l  (a5)+,VBL.w
                move.l  (a5)+,HBL.w
                move.w  (a5)+,COLOUR.w
                move.l  (a5)+,$134.w
                move.l  (a5)+,$120.w
                move.l  (a5)+,$114.w
                move.l  (a5)+,$110.w
                move.b  (a5)+,$FFFFFA07.w
                move.b  (a5)+,$FFFFFA09.w
                move.b  (a5)+,$FFFFFA13.w
                move.b  (a5)+,$FFFFFA15.w
                move.b  (a5)+,$FFFFFA19.w
                move.b  (a5)+,$FFFFFA1B.w
                move.b  #192,$FFFFFA23.w        ; the system's 200 Hz count
                move.b  baud(pc),$FFFFFA25.w    ; the speed of the serial port
                move.b  (a5)+,$FFFFFA1D.w
                move.b  (a5)+,conterm.w
                bsr     drained                 ; now that a byte interrupts
                moveq   #0,d0                   ; the list, where a page is
                bsr     turned                  ; shown
                move.w  (sp)+,sr
                rts

; ---------------------------------------------------------- the subtunes

; names: returns the address of the '!#SN' tag of the SNDH file in a0, or 0 if
; it does not have one. d0 is clobbered.
;
; It reads the tag block one tag at a time, from the first one at 16
; (BINARIES.md 3.2). FRMS has a long for each subtune, and TIME a word. Every
; other tag, and a pad, ends at its zero byte, so the letters of a tag inside
; a title are read as text. The tags that matter here are at even addresses.
; The search ends at HDNS, the end of the block, or at the first byte of the
; core.
names:
                move.l  a1,-(sp)
                lea     sndh(pc),a0
                movea.l a0,a1
                adda.l  core(pc),a1
                lea     16(a0),a0
.tag:           cmpa.l  a1,a0
                bcc.s   .none
                move.w  a0,d0
                btst    #0,d0
                bne.s   .text
                move.l  (a0),d0
                cmp.l   #'!#SN',d0
                beq.s   .found
                cmp.l   #'HDNS',d0
                beq.s   .none
                cmp.l   #'FRMS',d0
                beq.s   .longs
                cmp.l   #'TIME',d0
                beq.s   .words
.text:          tst.b   (a0)+
                bne.s   .text
                bra.s   .tag
.longs:         move.w  subtunes(pc),d0
                add.w   d0,d0
                bra.s   .counts
.words:         move.w  subtunes(pc),d0
.counts:        add.w   d0,d0
                lea     4(a0,d0.w),a0
                bra.s   .tag
.none:          suba.l  a0,a0
.found:         movea.l (sp)+,a1
                rts

; name_of: returns the address of the name of subtune d0.w, from 0, in a0, or
; 0 if the file does not have one. d0 and d1 are clobbered.
;
; A file with several subtunes has the '!#SN' tag. After it is a table with a
; word for each name, which is its offset from the first byte of the tag. A
; file with one subtune does not have this tag, and its title is the name. The
; block begins with 'TITL' and that text, so these are always at the same
; place (BINARIES.md 3).
name_of:
                move.w  d0,d1
                bsr     names
                move.l  a0,d0
                beq.s   .title
                add.w   d1,d1
                adda.w  4(a0,d1.w),a0
                rts
.title:         lea     sndh(pc),a0
                cmpi.l  #'TITL',16(a0)
                bne.s   .none
                lea     20(a0),a0
                rts
.none:          suba.l  a0,a0
                rts

; two: returns the two digits of d0.w, 0 to 99, in d1.b and d2.b. d0 is
; clobbered. A set has at most 99 subtunes, because the '##' tag has two
; digits (BINARIES.md 3).
two:
                ext.l   d0
                divu    #10,d0
                move.w  d0,d1
                add.b   #'0',d1
                swap    d0
                move.w  d0,d2
                add.b   #'0',d2
                swap    d0
                rts

; padded: writes the name of subtune d0.w, from 0, to (a1). A name that is too
; long for the screen is cut, and a shorter one gets spaces, so that it covers
; the previous name. On return a1 is after the last byte. d0 to d3 and a0 are
; clobbered.
padded:
                bsr     name_of
                move.l  a0,d1
                bne.s   .named
                lea     unnamed(pc),a0          ; "subtune", where the file
.named:         move.w  wide(pc),d3             ; names none
                sub.w   #SAYING_LESS,d3
                subq.w  #1,d3
.name:          move.b  (a0)+,d0
                beq.s   .pad
                move.b  d0,(a1)+
                dbra    d3,.name
                rts
.pad:           move.b  #' ',(a1)+
                dbra    d3,.pad
                rts

; entry: writes the entry of subtune d0.w, from 0, for the list to (a1): two
; spaces, its number from 1, two spaces, and as much of its name as fits. It
; is padded to d5.w characters, and a1 is after them on return. Every other
; register is kept, because the loop over the rows has its counts and widths
; in them.
entry:
                movem.l d0-d7/a0/a2,-(sp)
                move.w  d0,d4                   ; two and name_of clobber d0
                movea.l a1,a2                   ; where the cell begins
                move.b  #' ',(a1)+
                move.b  #' ',(a1)+
                move.w  d4,d0
                addq.w  #1,d0
                bsr     two
                move.b  d1,(a1)+
                move.b  d2,(a1)+
                move.b  #' ',(a1)+
                move.b  #' ',(a1)+
                move.w  d4,d0
                bsr     name_of
                move.l  a0,d1
                bne.s   .named
                lea     unnamed(pc),a0
; Six columns are before the name, and one space comes after it. A name
; therefore has at most the width less seven, and dbra counts from one less.
; An entry is then one character shorter than its column, and a row of full
; entries one character shorter than the screen. A row with the width of the
; screen would move the cursor to the next row, and use an extra one.
.named:         move.w  d5,d3
                subq.w  #8,d3
                bmi.s   .filled
.name:          move.b  (a0)+,d0
                beq.s   .filled
                move.b  d0,(a1)+
                dbra    d3,.name
.filled:        move.l  a1,d0
                sub.l   a2,d0                   ; what the cell came to
                move.w  d5,d3
                sub.w   d0,d3
                bls.s   .done
                subq.w  #1,d3
.pad:           move.b  #' ',(a1)+
                dbra    d3,.pad
.done:          movem.l (sp)+,d0-d7/a0/a2
                rts

; select: selects subtune d0.w, at level 7. It stops the current one, writes
; the playing line and the details, and starts the new one. d0 and a0 are
; clobbered.
select:         move.w  #$2700,sr
                lea     playing(pc),a0
                move.w  d0,(a0)
                movea.l entries(pc),a0
                jsr     4(a0)                   ; exit: skipped where none plays
                bsr     written
                move.w  playing(pc),d0
                bsr     start
; If the subtune or the frame timer uses Timer D, the serial port has another
; speed, and TOS would read and send wrong bytes. Its interrupts are masked
; then. They stay enabled, so that one which is due is made after the subtune.
                btst    #4,$FFFFFA09.w
                beq.s   .free
                moveq   #TIMERS_A,d0
                and.b   d0,$FFFFFA13.w
                moveq   #TIMERS_B,d0
                and.b   d0,$FFFFFA15.w
.free:          move.w  #$2300,sr
                rts

; written: writes the text for the playing subtune. The playing line and its
; name go to said_row, over the previous ones. The details go to the rows from
; under, or to the pages. If a page was shown, the first of the new pages is
; shown now. Every register is kept.
written:        movem.l d0-d7/a0-a6,-(sp)
                move.w  said_row(pc),d0
                bsr     saying
                move.l  details(pc),d0
                beq.w   .out
                move.w  playing(pc),d0
                bsr     origin
                movea.l a0,a4
                moveq   #0,d6                   ; the page
                move.w  room(pc),d0
                bne.s   .paged
                move.w  under(pc),d5
                moveq   #SCREEN_ROWS,d7
                cmp.w   d7,d5                   ; the list has every row
                bcc.s   .out
                bsr     filled
                bra.s   .out
.paged:         movea.l pages_at(pc),a5
                move.l  v_bas_ad.w,-(sp)
.page:          addq.w  #1,d6
                move.l  a5,v_bas_ad.w           ; TOS writes the page, which
                lea     line(pc),a1             ; is cleared
                move.b  #27,(a1)+
                move.b  #'E',(a1)+
                bsr     printed
                moveq   #0,d0
                bsr     saying
                moveq   #PAGE_AT,d5
                moveq   #PAGE_END,d7
                bsr     filled
.empty:         cmpi.b  #10,(a4)+               ; a page begins at a letter
                beq.s   .empty
                subq.l  #1,a4
                bsr     keyed
                tst.b   (a4)
                beq.s   .ended
                cmp.w   room(pc),d6
                beq.s   .ended
                lea     PAGE(a5),a5
                bra.s   .page
.ended:         move.l  (sp)+,v_bas_ad.w
                lea     line(pc),a1             ; TOS has its cursor as an
                moveq   #SCREEN_ROWS-1,d0       ; address, and that is still
                bsr     placed                  ; in the page. This move puts
                bsr     printed                 ; it on the screen
                lea     pages(pc),a0
                move.w  d6,(a0)
                move.w  page(pc),d0             ; the list is left shown
                beq.s   .out
                moveq   #1,d0
                bsr     turned
.out:           movem.l (sp)+,d0-d7/a0-a6
                rts

; saying: writes the playing line on row d0.w of the screen to which TOS
; writes, and the name on the row after it. d0 to d3 and a0 to a2 are
; clobbered.
saying:         move.w  d0,d3
                lea     line(pc),a1
                bsr     placed
                moveq   #'2',d0                 ; green, whose bit 0, the
                move.w  resolution(pc),d1       ; plane of high resolution,
                cmp.w   #1,d1                   ; is clear
                bls.s   .green
                moveq   #'?',d0
.green:         bsr     colour
                lea     plays(pc),a0
                bsr     joined
                move.w  playing(pc),d0
                bsr     two
                move.b  d1,(a1)+
                move.b  d2,(a1)+
                move.b  #'/',(a1)+
                move.w  subtunes(pc),d0
                bsr     two
                move.b  d1,(a1)+
                move.b  d2,(a1)+
                move.w  d3,d0
                addq.w  #1,d0
                bsr     placed
                move.b  #' ',(a1)+
                move.b  #' ',(a1)+
                move.w  playing(pc),d0
                subq.w  #1,d0
                bsr     padded

; said: prints the buffer at line, which ends at (a1), and then sets the
; normal colour of the text. The BIOS writes each byte. GEMDOS would need more
; time for a byte, and would move the pressed keys from the buffer of the BIOS
; to another one, which pressed does not read. d0 to d2 and a0 to a2 are
; clobbered.
said:           bsr     plain
printed:        clr.b   (a1)
                move.l  a3,-(sp)
                lea     line(pc),a3
.byte:          moveq   #0,d0
                move.b  (a3)+,d0
                beq.s   .out
                move.w  d0,-(sp)
                move.w  #CON,-(sp)
                move.w  #Bconout,-(sp)
                trap    #BIOS
                addq.l  #6,sp
                bra.s   .byte
.out:           movea.l (sp)+,a3
                rts

; filled: writes the text at (a4) in the rows from d5.w to the one before
; d7.w, and clears the rest of each row. On return a4 is at the text that is
; left, and d5 is equal to d7. d0 to d4 and a0 to a3 are clobbered.
;
; A row is one column shorter than the screen, so that the cursor does not
; wrap. d6.w is the page, or 0 for the rows under the list. If the text
; continues after the last row, but there is no room for another page, that
; row ends with three points. The same is so for the last row under the list.
;
; Between two rows it reads a byte of the keyboard, so that the ACIA is empty
; for the next one, and sets unread for the main loop.
filled:         lea     line(pc),a1
                move.w  d5,d0
                bsr     placed
                movea.l a1,a2                   ; where the text begins
                movea.l a4,a0
                move.w  indent(pc),-(sp)
                move.w  wide(pc),d3
                subq.w  #1,d3
                bsr     wrapped
                move.w  (sp)+,d2                ; the indent before the row
                addq.w  #1,d5
                cmp.w   d7,d5
                bne.s   .fits
                tst.b   (a0)
                beq.s   .fits
                cmp.w   room(pc),d6
                bne.s   .fits
                lea     indent(pc),a0           ; the row once more, three
                move.w  d2,(a0)                 ; columns short
                movea.l a4,a0
                movea.l a2,a1
                subq.w  #3,d3
                bsr     wrapped
                moveq   #2,d0
.points:        move.b  #'.',(a1)+
                dbra    d0,.points
.fits:          movea.l a0,a4
                move.b  #27,(a1)+
                move.b  #'K',(a1)+
                bsr     printed
                btst    #0,$FFFFFC00.w
                beq.s   .quiet
                bsr     heard
                lea     unread(pc),a0
                st      (a0)
.quiet:         cmp.w   d7,d5
                bcs.s   filled
                rts

; keyed: writes the keys of page d6.w on its last row: UP, DOWN if the text at
; (a4) continues and there is a page for it, and the two that end the program.
; d0 to d2 and a0 to a2 are clobbered.
keyed:          lea     line(pc),a1
                moveq   #KEYS_AT,d0
                bsr     placed
                bsr     coloured
                lea     to_back(pc),a0
                cmp.w   #1,d6
                bhi.s   .up
                move.w  subtunes(pc),d0
                cmp.w   #1,d0
                bls.s   .up
                lea     to_list(pc),a0
.up:            bsr     joined
                tst.b   (a4)
                beq.s   .ends
                cmp.w   room(pc),d6
                beq.s   .ends
                lea     to_more(pc),a0
                bsr     joined
.ends:          lea     to_end(pc),a0
                bsr     joined
                bra.w   said

; turned: shows page d0.w, from 1, or the list for 0. It writes the two bytes
; of the video base, and the display changes from the next frame on. If the
; subtune does not have that page, or the program does not have pages, the
; screen stays as it is. d0 and a0 are clobbered.
turned:         move.w  room(pc),-(sp)
                tst.w   (sp)+
                beq.s   .out
                cmp.w   pages(pc),d0
                bhi.s   .out
                lea     page(pc),a0
                move.w  d0,(a0)
                lea     saved+34(pc),a0         ; the list's two bytes
                subq.w  #1,d0
                bcs.s   .shows
                mulu.w  #PAGE,d0
                add.l   pages_at(pc),d0
                lea     turned_to(pc),a0
                lsr.l   #8,d0
                move.w  d0,(a0)
.shows:         move.b  (a0)+,VIDEO.w
                move.b  (a0),VIDEO+2.w
.out:           rts

; origin: returns the text of subtune d0.w, from 1, in a0. The details have a
; long for it, the offset from the first long. It also clears the indent for
; the first row. d0 is clobbered.
origin:         lea     indent(pc),a0
                clr.w   (a0)
                movea.l details(pc),a0
                subq.w  #1,d0
                add.w   d0,d0
                add.w   d0,d0
                adda.l  (a0,d0.w),a0
                rts

; placed: writes to (a1) the bytes that move the cursor to the first column of
; row d0.w. On return a1 is after them. d0 is clobbered.
placed:         move.b  #27,(a1)+
                move.b  #'Y',(a1)+
                add.b   #32,d0
                move.b  d0,(a1)+
                move.b  #32,(a1)+
                rts

; These write to (a1) the bytes that set the colour of the text after them.
; coloured is colour 1. plain is 15, which is INK in each resolution, because
; only the bits for its planes count. colour uses bits 0 to 3 of d0.b. d0 is
; clobbered.
coloured:       moveq   #'1',d0
                bra.s   colour
plain:          moveq   #'?',d0
colour:         move.b  #27,(a1)+
                move.b  #'b',(a1)+
                move.b  d0,(a1)+
                rts

; joined: copies the text at (a0), up to its zero byte, to (a1). On return a1
; is after it. a0 is clobbered.
joined:         move.b  (a0)+,(a1)+
                bne.s   joined
                subq.l  #1,a1
                rts

; wrapped: copies as much of the text at (a0) as fits in a row of d3.w columns
; to (a1). d0 to d2, d4 and a3 are clobbered.
;
; The row ends at the end of the paragraph, or at the last space that fits. A
; word that is longer than a row is cut at the end of the row. A label is at
; the beginning of a paragraph and is shorter than a row. Its width is stored
; in indent, and the other rows of that paragraph begin with as many spaces.
;
; On return a0 is at the text for the next row, after the line feed or the
; spaces, or at the zero byte at the end. a1 is after the row.
wrapped:        lea     indent(pc),a3
                moveq   #0,d4                   ; the characters of the row
                cmpi.b  #LABEL,(a0)
                bne.s   .indent
                addq.l  #1,a0
                bsr     coloured
.label:         move.b  (a0)+,d1
                cmp.b   #LABEL,d1
                beq.s   .labelled
                move.b  d1,(a1)+
                addq.w  #1,d4
                bra.s   .label
.labelled:      move.w  d4,(a3)
                bsr     plain
                bra.s   .begins
.space_in:      move.b  #' ',(a1)+
                addq.w  #1,d4
.indent:        cmp.w   (a3),d4
                bcs.s   .space_in
.begins:        move.w  d4,d0
                suba.l  a3,a3                   ; the space at which the row
                                                ; can end, or 0. d4 is the
                                                ; number of characters
                                                ; before it
.byte:          move.b  (a0),d1
                beq.s   .out
                cmp.b   #10,d1
                beq.s   .paragraph
                cmp.b   #' ',d1
                bne.s   .letter
                movea.l a0,a3
                move.w  d0,d4
.letter:        cmp.w   d3,d0
                bcc.s   .full
                move.b  d1,(a1)+
                addq.l  #1,a0
                addq.w  #1,d0
                bra.s   .byte
.full:          move.l  a3,d2
                beq.s   .out
                movea.l a3,a0
                sub.w   d4,d0
                suba.w  d0,a1
.space:         cmpi.b  #' ',(a0)
                bne.s   .out
                addq.l  #1,a0
                bra.s   .space
.paragraph:     addq.l  #1,a0
                lea     indent(pc),a3
                clr.w   (a3)
.out:           rts

; typed: adds the digit d0.b, 0 to 9, to the number that is being typed, and
; starts the pause. That is half a second, counted in calls of play, in which
; the next digit has to come. A set with more than nine subtunes needs two
; digits. If the second does not come, the first is the complete number.
;
; If the number would be larger than the set, it begins again with this digit.
; In a set of thirteen, 9 is 9, and 1 and then 3 is 13. If a second digit is
; not possible, the subtune is started at once, as for 2 in that set.
typed:
                movem.l d0-d1/a0,-(sp)
                move.w  pending(pc),d1
                mulu    #10,d1
                add.w   d0,d1
                cmp.w   subtunes(pc),d1
                bls.s   .keep
                move.w  d0,d1
.keep:          lea     pending(pc),a0
                move.w  d1,(a0)
                move.w  rate(pc),d0
                addq.w  #1,d0
                lsr.w   #1,d0
                move.w  d0,waiting-pending(a0)
                mulu    #10,d1
                cmp.w   subtunes(pc),d1
                bls.s   .wait
                clr.w   waiting-pending(a0)
.wait:          movem.l (sp)+,d0-d1/a0
                rts

; After the pause, this starts the subtune with the number that was typed. A
; number outside the set is ignored.
take:
                movem.l d0-d1/a0,-(sp)
                move.w  pending(pc),d0
                lea     pending(pc),a0
                clr.w   (a0)
                tst.w   d0
                beq.s   .no
                cmp.w   subtunes(pc),d0
                bhi.s   .no
                bsr     select
.no:            movem.l (sp)+,d0-d1/a0
                rts

; drained: lets the routines of TOS read the bytes in the two ACIAs, of the
; keyboard and of the MIDI port. Both share one input of the MFP, which
; interrupts when it goes low: with a byte left in either, no later byte
; interrupts.
drained:        btst    #4,$FFFFFA01.w
                bne.s   .none
                movem.l d0-d7/a0-a6,-(sp)
                movea.l vectors(pc),a0
                movea.l MIDISYS(a0),a0
                suba.l  a5,a5
                jsr     (a0)
                movem.l (sp)+,d0-d7/a0-a6
                bsr.s   heard
                bra.s   drained
.none:          rts

; parked: deselects both floppy drives once their motor has stopped, as TOS
; does. While the motor turns, the drive stays selected, because the
; controller stops it by the index pulses of the selected drive. a0 and d0 are
; clobbered.
parked:         lea     off(pc),a0
                tst.b   (a0)
                bne.s   .out
                move.w  #$80,$FFFF8606.w        ; the status of the controller
                move.w  $FFFF8604.w,d0
                btst    #7,d0                   ; the motor
                bne.s   .out
                st      (a0)
                move.w  sr,-(sp)
                move.w  #$2700,sr               ; a tick selects a register too
                move.b  #14,$FFFF8800.w
                moveq   #%111,d0                ; side 0 and neither drive
                or.b    $FFFF8800.w,d0
                move.b  d0,$FFFF8802.w
                move.w  (sp)+,sr
.out:           rts

; heard: lets the routine of TOS read the byte in the ACIA of the keyboard.
; TOS calls that routine with 0 in a5. Every register is kept.
heard:          movem.l d0-d7/a0-a6,-(sp)
                movea.l vectors(pc),a0
                movea.l IKBDSYS(a0),a0
                suba.l  a5,a5
                jsr     (a0)
                movem.l (sp)+,d0-d7/a0-a6
                rts

; pressed: returns the scan code of the next pressed key from the buffer of
; the BIOS in d0.b, and sets the flags for it. It is 0 if the buffer is empty.
pressed:        movem.l d1-d2/a0-a2,-(sp)
                move.w  #CON,-(sp)
                move.w  #Bconstat,-(sp)
                trap    #BIOS
                addq.l  #4,sp
                tst.w   d0
                beq.s   .empty
                move.w  #CON,-(sp)
                move.w  #Bconin,-(sp)
                trap    #BIOS
                addq.l  #4,sp
                swap    d0                      ; the scan code, bits 16 to 23
.empty:         movem.l (sp)+,d1-d2/a0-a2
                tst.b   d0
                rts

; ikbd: sends the byte in d0.b to the keyboard chip, when its ACIA is ready
; for it.
ikbd:           btst    #1,$FFFFFC00.w
                beq.s   ikbd
                move.b  d0,$FFFFFC02.w
                rts

; serial: stops the frame timer, and restores the serial port of TOS. Of the
; interrupts of the MFP only those of that port are then enabled and unmasked,
; if TOS had them on. If Timer D was the frame timer, its count and prescaler
; are again those of TOS. Otherwise it runs on, because the core restores it at
; exit. The level is 7. a0 is clobbered.
serial:         move.l  d0,-(sp)
                lea     saved+SAV_IMRA(pc),a0
                moveq   #SERIAL_A,d0
                and.b   (a0)+,d0
                move.b  d0,$FFFFFA13.w
                moveq   #SERIAL_B,d0
                and.b   (a0)+,d0
                move.b  d0,$FFFFFA15.w
                andi.b  #$0F,$FFFFFA1D.w        ; Timer C
                bclr    #4,$FFFFFA09.w
                beq.s   .runs
                clr.b   $FFFFFA1D.w
                move.b  baud(pc),$FFFFFA25.w
                moveq   #7,d0
                and.b   SAV_TCDCR-SAV_IMRA-2(a0),d0
                move.b  d0,$FFFFFA1D.w
.runs:          moveq   #SERIAL_B,d0
                and.b   d0,$FFFFFA09.w
                move.l  (sp)+,d0
                rts

; start: starts subtune d0.w and its clock, at level 7. That is the VBL or the
; frame timer, as clock below selects. The previous subtune has already been
; stopped (select). The number of rows that are left, the byte done, and a
; number that is being typed are not changed, because at the end of a subtune
; the next one starts here as well.
start:
                lea     over(pc),a0
                clr.b   (a0)
                bsr     clock
; Stops the frame timer of the previous subtune. This one can have the other
; timer, and then an effect of this one can use the timer that stops here.
                bsr     serial
                bsr     timed
                movea.l entries(pc),a0
                btst    #3,flags+1(pc)
                bne.s   .ring
                jsr     (a0)                    ; init
                bra.s   .inited
; Passes the header of the ring in a4, with 'YMXR' in d1 and d2, and -1 in a0
; to a3 because there are no callbacks. Before init, the header gets the
; length of a frame of the clock and the G of the subtune, a word in the data
; of the program. Init returns the address of advance in a0, which is stored.
; It stays -1 if init did not accept the tune.
.ring:          movem.l d1-d2/a0-a5,-(sp)
                movea.l a0,a5
                lea     ring_head+16(pc),a4
                move.l  length(pc),(a4)+        ; the frame timer's
                clr.w   (a4)+
                btst    #0,vbled(pc)
                beq.s   .g
                move.l  #PAL_VBL,-6(a4)
                move.w  #PAL_VBLF,-2(a4)
.g:             movea.l gs(pc),a1
                move.w  d0,d1
                add.w   d1,d1
                move.w  -2(a1,d1.w),(a4)
                move.l  #$594D5852,d1           ; 'YMXR'
                move.l  d1,d2
                movea.w #-1,a0
                movea.w #-1,a1
                movea.w #-1,a2
                movea.w #-1,a3
                lea     ring_head(pc),a4
                jsr     (a5)                    ; init
                lea     advance(pc),a1
                move.l  a0,(a1)
                bsr     locate
; Fills the ring at once, at level 7, so that it is full at the first tick
; after the start (BINARIES.md 4.7 step 2).
                move.l  a0,d0
                bmi.s   .filled
                btst    #5,flags+1(pc)
                bne.s   .barred
                moveq   #0,d0
                jsr     (a0)                    ; the advance
                bra.s   .filled
.barred:        bsr     barred
.filled:        movem.l (sp)+,d1-d2/a0-a5
                bra.s   .clocked
.inited:        bsr     locate
.clocked:
                btst    #0,vbled(pc)
                beq.s   .timer
                lea     vbl_first(pc),a0
                move.l  a0,VBL.w
                rts
; The frame timer: Timer D if bit 4 of the flags is set, and otherwise Timer
; C. The VBL vector gets vbl_none, and the count of the rows begins again.
; Then the vector, the count and the prescaler of the timer are written, and
; the bits of the other timer in TCDCR stay as they are. The timer is stopped
; here, so its first tick comes after a full count. The pending bit is
; cleared, and the interrupt is enabled and unmasked.
.timer:         lea     vbl_none(pc),a0
                move.l  a0,VBL.w
                lea     accumulated(pc),a0
                move.w  ticked(pc),d0
                neg.w   d0
                move.w  d0,(a0)
                move.w  prescaler(pc),d0
                btst    #4,flags+1(pc)
                bne.s   .timer_d
                lea     ended(pc),a0
                move.b  #255-(1<<5),(a0)
                lea     row_tick(pc),a0
                move.l  a0,$114.w
                move.b  counted+1(pc),$FFFFFA23.w
                lsl.b   #4,d0
                andi.b  #$0F,$FFFFFA1D.w
                or.b    d0,$FFFFFA1D.w
                move.b  #255-(1<<5),$FFFFFA0D.w
                bset    #5,$FFFFFA09.w
                bset    #5,$FFFFFA15.w
                rts
.timer_d:       lea     ended(pc),a0
                move.b  #255-(1<<4),(a0)
                lea     row_tick(pc),a0
                move.l  a0,$110.w
                move.b  counted+1(pc),$FFFFFA25.w
                andi.b  #$F0,$FFFFFA1D.w
                or.b    d0,$FFFFFA1D.w
                move.b  #255-(1<<4),$FFFFFA0D.w
                bset    #4,$FFFFFA09.w
                bset    #4,$FFFFFA15.w
                rts

; timed: with bit 7 of the flags, copies the clock of subtune d0.w from the
; data of the program into the descriptor. Every register is kept.
timed:          btst    #7,flags+1(pc)
                beq.s   .out
                movem.l d0/a0-a1,-(sp)
                subq.w  #1,d0
                mulu    #CLOCK,d0
                movea.l clocks(pc),a0
                adda.l  d0,a0
                lea     subtunes(pc),a1
                move.w  (a0)+,rate-subtunes(a1)
                move.w  (a0)+,d0
                bclr    #4,flags+1-subtunes(a1)
                or.b    d0,flags+1-subtunes(a1)
                move.l  (a0)+,prescaler-subtunes(a1) ; and the count
                move.w  (a0)+,ticked-subtunes(a1)
                move.l  (a0),length-subtunes(a1)
                movem.l (sp)+,d0/a0-a1
.out:           rts

; clock: selects the clock of a subtune, and stores it in vbled. It is 1 for
; the VBL. That needs bit 1 or bit 2 of the flags, and a colour display at 50
; Hz: bit 1 of the resolution at $FF8260 is clear, for low or medium, and bit 1
; of the sync mode at $FF820A is set. Otherwise it is 0, for the frame timer.
; Every register is kept.
clock:          move.l  a0,-(sp)
                lea     vbled(pc),a0
                clr.b   (a0)
                btst    #1,flags+1(pc)
                bne.s   .reads
                btst    #2,flags+1(pc)
                beq.s   .out
.reads:         btst    #1,$FFFF8260.w          ; set in high resolution
                bne.s   .out
                btst    #1,$FFFF820A.w          ; clear at 60 Hz
                beq.s   .out
                move.b  #1,(a0)
.out:           movea.l (sp)+,a0
                rts

; fill: with a buffered core, the main loop calls advance here for as many
; frames as the ring has room for. Every register is kept.
fill:           btst    #3,flags+1(pc)
                beq.s   .none
                movem.l d0/a0,-(sp)
                move.l  advance(pc),d0
                bmi.s   .kept
                movea.l d0,a0
                btst    #5,flags+1(pc)
                bne.s   .barred
                moveq   #0,d0
                jsr     (a0)
.kept:          movem.l (sp)+,d0/a0
.none:          rts
.barred:        bsr     barred
                bra.s   .kept

; barred: calls the advance in a0 for one frame at a time until the ring is
; full. For each frame it first writes V to the byte after the ring that
; belongs to its slot. value returns 2V, so that is halved, and shown doubles
; it again. Every register is kept.
barred:         movem.l d0-d1/a1-a2,-(sp)
.frame:         lea     ring_head(pc),a1
                move.w  10(a1),d1               ; the slot the advance writes
                lsr.w   #BAR_SHIFT,d1           ; next
                movea.l (a1),a2
                adda.l  4(a1),a2                ; past the ring's bytes
                bsr     value
                lsr.w   #1,d0                   ; V
                move.b  d0,(a2,d1.w)
                moveq   #1,d0
                jsr     (a0)
                tst.l   d0
                bne.s   .frame
                movem.l (sp)+,d0-d1/a1-a2
                rts

; locate: with bit 5 of the flags, finds the bar column of the subtune that
; starts (SPEC.md 1.13). Every register is kept.
;
; It stores the address of the row pointer, which is the long at 8 in the
; state block of DTX (DTX abi.md 3), and the displacement of the column from
; it, its slot times N. For DTX7 it is the slot times the stride in the format
; block of the reader, 256 or 128 (DTX abi.md 1). If the column is constant it
; stores the value instead (DTX SPEC.md 2.4 to 2.8), and if bit 4 of byte 10
; in the bound tune is clear, the value 0.
;
; The workspace is at the address of the core plus the offset at 32, rounded
; up to a long. The state block is in it at the offset in the word at 20 of
; the core (BINARIES.md 2.2).
locate:         btst    #5,flags+1(pc)
                beq.w   .none
                movem.l d0-d2/a0-a3,-(sp)
                movea.l entries(pc),a1          ; the core
                lea     state_at(pc),a3
                moveq   #0,d0
                move.w  24(a1),d0               ; its state byte (2.4)
                add.l   a1,d0
                move.l  d0,(a3)
                move.l  32(a1),d0               ; the workspace
                add.l   a1,d0
                addq.l  #3,d0
                andi.b  #$FC,d0
                movea.l d0,a0
                moveq   #0,d1
                move.w  20(a1),d1
                lea     8(a0,d1.l),a2           ; the row pointer
                lea     row_at(pc),a3
                move.l  a2,(a3)
                movea.l 4(a0),a2                ; the image
                movea.w 42(a2),a1               ; the stride for DTX7
                movea.l (a0),a0                 ; the bound tune
                lea     bar_value(pc),a3
                sf      (a3)
                btst    #4,10(a0)               ; the bar column (1.2)
                beq.s   .zero
                adda.l  20(a0),a2               ; its table
                move.w  8(a2),d1                ; C
                subq.w  #1,d1                   ; the bar column, the last
                moveq   #1,d2                   ; the column map, at 8 of the
                add.b   3(a2),d2                ; payload, or at 10 behind D
                and.w   #2,d2                   ; for DTX5 and DTX6, where bit
                lea     24(a2,d2.w),a0          ; 1 of the variant plus 1 is
                lea     bar_live(pc),a3         ; set
                moveq   #0,d0
                move.b  (a0,d1.w),d0
                cmp.b   #$FF,d0
                beq.s   .constant
                move.w  a1,d2
                cmp.b   #7,3(a2)
                beq.s   .strided
                move.w  16(a2),d2               ; N, for the others
.strided:       mulu    d2,d0                   ; its slot times the stride
                st      (a3)
                lea     bar_at(pc),a3
                move.w  d0,(a3)
                bra.s   .out
.zero:          sf      bar_live-bar_value(a3)
                bra.s   .out
.constant:      sf      (a3)
                moveq   #0,d2                   ; the constant columns before
                move.w  d1,d0                   ; it, whose values come first
                subq.w  #1,d0
                bmi.s   .at
.before:        cmp.b   #$FF,(a0,d0.w)
                bne.s   .slot
                addq.w  #1,d2
.slot:          dbra    d0,.before
.at:            adda.w  d2,a0
                adda.w  8(a2),a0                ; past the map's C bytes
                lea     bar_value(pc),a3
                move.b  (a0),(a3)
.out:           movem.l (sp)+,d0-d2/a0-a3
.none:          rts

; shown: returns 2V for the frame that play does next in d0.w. Every other
; register is kept. It is
;
; - 0 if the core does not play a tune, or has played its last row. In a
;   buffered core, the slot at the read index is then that for the end of the
;   tune.
; - with a buffered core, from the byte for the slot at the read index.
; - in other cases that of the row (value). That is also so if the ring is
;   empty, because play then runs advance itself.
shown:          movem.l d1/a0-a1,-(sp)
                moveq   #0,d0
                movea.l state_at(pc),a0
                move.b  (a0),d1
                and.b   #3,d1
                subq.b  #1,d1                   ; a tune, short of its end
                bne.s   .none
                btst    #3,flags+1(pc)
                beq.s   .row
                lea     ring_head(pc),a1
                move.w  8(a1),d1                ; the read index
                cmp.w   10(a1),d1               ; the write index
                beq.s   .row
                lsr.w   #BAR_SHIFT,d1
                movea.l (a1),a0
                adda.l  4(a1),a0
                move.b  (a0,d1.w),d0
                add.w   d0,d0
                bra.s   .none
.row:           bsr     value
.none:          movem.l (sp)+,d1/a0-a1
                rts

; value: returns 2V in d0.w, where V is the bar column of the row that play
; reads next. That is the constant, or the byte at the displacement from the
; row pointer. It is 0 if the core does not play a tune, or has played its
; last row. Every other register is kept.
value:          movem.l d1/a0,-(sp)
                moveq   #0,d0
                movea.l state_at(pc),a0
                move.b  (a0),d1
                and.b   #3,d1
                subq.b  #1,d1                   ; a tune, short of its end
                bne.s   .none
                move.b  bar_value(pc),d0
                move.b  bar_live(pc),d1
                beq.s   .none
                movea.l row_at(pc),a0
                movea.l (a0),a0
                adda.w  bar_at(pc),a0
                move.b  (a0),d0
.none:          add.w   d0,d0
                movem.l (sp)+,d1/a0
                rts

; vbl_first: the first VBL after a start. It only aims the vector at vbl, or
; at vbl_bands. If a VBL comes during a start, which is at level 7, the 68000
; acknowledges it when the level is lowered, in the middle of a frame. The
; first row therefore plays at the next VBL, at the beginning of a frame
; (doc/BINARIES.md 4.7).
vbl_first:
                move.l  a0,-(sp)
                lea     vbl(pc),a0
                btst    #5,flags+1(pc)
                beq.s   .aim
                lea     vbl_bands(pc),a0
.aim:           move.l  a0,VBL.w
                movea.l (sp)+,a0
                rte

; vbl: the VBL, which plays one row in each frame. The write after it is that
; of repaint.
vbl:
                bsr     tick
                eori.w  #0,COLOUR.w
                rte

; vbl_bands: the VBL with bit 5 of the flags. If a bar did not end because the
; HBL was masked, it restores the background. It then reads 2V for the next
; frame (shown), stores the low byte of the counter, and aims the HBL vector
; at hbl. If the code to which it returns has mask 3 or 1, and so is not hbl
; itself, it lowers that mask to 1.
vbl_bands:
                movem.l d0/a0,-(sp)
                lea     lines(pc),a0
                tst.w   (a0)
                ble.s   .armed
                move.w  saved+8(pc),COLOUR.w
.armed:         move.w  #-1,(a0)
                bsr     shown
                lea     bar_lines(pc),a0
                move.w  d0,(a0)
                lea     beam(pc),a0
                move.b  BEAM.w,(a0)
                lea     hbl(pc),a0
                move.l  a0,HBL.w
                move.w  8(sp),d0
                and.w   #$0700,d0
                cmp.w   #$0200,d0
                beq.s   .out
                andi.w  #$F8FF,8(sp)
                ori.w   #$0100,8(sp)
.out:           bsr.s   repaint
                movem.l (sp)+,d0/a0
                rte

; repaint: writes the background one line after the VBL, and leaves the colour
; as it is. Hatari puts a write in the first 64 cycles of a frame on line 0 of
; the frame before, which it then draws. If that write begins the stripe of a
; tick (the player, ticks.S, MARK), the lines above the next write of that
; frame have its colour. This write is above the first visible line, and too
; late for line 0. d0 is clobbered.
repaint:        moveq   #40-1,d0                ; 12 cycles each
.line:          dbra    d0,.line
                eori.w  #0,COLOUR.w
                rts

; hbl: the HBL with bit 5 of the flags. Before the display, it waits for the
; first line where the counter has changed. It then plays the frame between
; the two bands (banded), and stores the 2V lines that the VBL has read. Each
; following line counts one down. The last one restores the background, the
; HBL vector that the program found, and mask 3 of the interrupted code.
;
; It runs at level 4, so that a VBL waits for it. A band can last until the
; VBL, which then sets lines and the vector for the next frame. If the VBL
; came between the read of lines and the last write here, this handler would
; undo that, and the next frame would not play.
hbl:            movem.l d0/a0,-(sp)
                move.w  #$2400,sr
                lea     lines(pc),a0
                move.w  (a0),d0
                bmi.s   .display
                subq.w  #1,d0
                move.w  d0,(a0)
                bne.s   .out
.end:           move.w  saved+8(pc),COLOUR.w
                move.l  saved+4(pc),HBL.w
                ori.w   #$0300,8(sp)
.out:           movem.l (sp)+,d0/a0
                rte
.display:       move.b  BEAM.w,d0
                cmp.b   beam(pc),d0
                beq.s   .out
                bsr     banded
                lea     lines(pc),a0
                move.w  bar_lines(pc),(a0)
                beq.s   .end
                bra.s   .out

; vbl_none: the VBL while the frame timer plays. It only writes the background
; (repaint). The handler of TOS has a delay in its floppy routine that reads
; the data register of Timer C until it changes. If a tune stops Timer C, the
; processor would stay in that loop, at level 4 (doc/BINARIES.md 4.7).
vbl_none:       move.l  d0,-(sp)
                bsr.s   repaint
                move.l  (sp)+,d0
                rte

; tick: calls play once, and then counts for the program. Every register is
; kept. The play entry keeps them all (BINARIES.md 2.9), so tick saves only
; the three that it uses.
;
; The number of rows to play is in the descriptor and is counted down. At 0
; the byte done is set, and the program ends.
;
; The end of a tune does not end the program. In the call after the last row,
; bit 1 of the state byte of the core is set (BINARIES.md 2.4). In a set, this
; then sets over, and does not count a row. The main loop reads that and
; starts the next subtune, because a start calls the exit and the init of the
; core and sets up the clock, which a handler cannot do to itself. A single
; tune goes quiet at its end. Every call then still counts as a row, so that
; the program can end.
;
; A core with the raster monitor marks each tick (the player,
; doc/performance.md) on the screen, which this program has cleared.
tick:
                movem.l d0/a0-a1,-(sp)
                lea     waiting(pc),a0          ; the pause after a digit,
                tst.w   (a0)                    ; which the key loop reads
                beq.s   .paused
                subq.w  #1,(a0)
.paused:        move.b  done(pc),d0
                bne.s   tick_out
                movea.l entries(pc),a1
                jsr     8(a1)
tick_counts:
                move.w  subtunes(pc),d0
                cmp.w   #1,d0
                bls.s   .row
                move.w  24(a1),d0
                btst    #1,(a1,d0.w)
                bne.s   .over
.row:           lea     rows(pc),a0
                move.l  (a0),d0
                beq.s   tick_out                ; no count asked for
                subq.l  #1,d0
                move.l  d0,(a0)
                bne.s   tick_out
                lea     done(pc),a0
                st      (a0)
                bra.s   tick_out
.over:          lea     over(pc),a0
                st      (a0)
tick_out:       movem.l (sp)+,d0/a0-a1
                rts

; banded: tick with the bands. The background is red during the call of play
; and yellow after it. Then it counts as tick does.
banded:
                movem.l d0/a0-a1,-(sp)
                lea     waiting(pc),a0
                tst.w   (a0)
                beq.s   .paused
                subq.w  #1,(a0)
.paused:        move.b  done(pc),d0
                bne.s   tick_out
                movea.l entries(pc),a1
                move.w  #BAND_PLAY,COLOUR.w
                jsr     8(a1)
                move.w  #BAND_BAR,COLOUR.w
                bra.s   tick_counts

; row_tick: the frame timer, C or D. It ticks as often a second as the
; descriptor has at +28. Each tick adds the rate to a count. When this reaches
; that number, a row plays, and the number is subtracted. The tool sets the
; timer to a multiple of the rate (BINARIES.md 4.10), so that a row plays
; after a fixed number of ticks, and the count returns to its first value. The
; count is stored less that number, so that a row is due from 0 on.
;
; The level is lowered first, so that a timer of higher priority waits for one
; instruction. The byte `ended` then ends the interrupt, for Timer D or Timer C,
; before the row, so that every timer of the effects can tick during the row.
;
; This timer can therefore also tick during the rest of the handler. If busy
; is set, such a tick only adds its rate. The count is changed by single
; instructions, and tested once more after busy is set and after it is
; cleared, so that each row plays once, and none is left for the next tick.
row_tick:       move.w  #$2500,sr
                move.l  a0,-(sp)
                move.w  d0,-(sp)
                lea     accumulated(pc),a0
                move.w  rate(pc),d0
                add.w   d0,(a0)
                bpl.s   .due
.out:           move.b  ended(pc),$FFFFFA11.w
.done:          move.w  (sp)+,d0
                movea.l (sp)+,a0
                rte
.due:           tas     busy-accumulated(a0)
                bne.s   .out                    ; inside a row
                move.b  ended(pc),$FFFFFA11.w
                tst.w   (a0)
                bmi.s   .played
                move.w  ticked(pc),d0
                sub.w   d0,(a0)
                bsr     tick
.played:        clr.b   busy-accumulated(a0)
                tst.w   (a0)
                bmi.s   .done
                bra.s   .due

clear:          dc.b    27,"E",0                ; VT52: the screen cleared
; The banner, one row, and for a set the row with the keys that select a
; subtune and an empty one. The version is the first one in pom.xml, that of
; the release (BinariesTest).
text:           dc.b    "YMXR 0.48.2 at $"
hex:            dc.b    "00000000"
                dc.b    ", SPACE ends",13,10,0
picks:          dc.b    "LEFT, RIGHT or a number"
picks_a:        dc.b    " picks a tune",13,10,13,10,0
needs:          dc.b    13,10,"This tune needs a 50 Hz colour display",13,10
                dc.b    "Any key ends the program",13,10,0
plays:          dc.b    "playing ",0
; The keys of the pages. DOWN goes on the row with the keys of the list, over
; the end of its text. The others are the parts of the last row of a page.
turns:          dc.b    27,"Y",32+1,32+picks_a-picks,27,"b1, DOWN for notes",27,"b?",0
turns_one:      dc.b    27,"Y",32+ALONE_AT+3,32,27,"b1DOWN for notes",27,"b?",0
to_list:        dc.b    "UP list, ",0
to_back:        dc.b    "UP back, ",0
to_more:        dc.b    "DOWN more, ",0
to_end:         dc.b    "SPACE or ESC ends",0
unnamed:        dc.b    "subtune",0
digits:         dc.b    "0123456789ABCDEF"
                .even
saved:          dcb.b   36,0                    ; the state of the machine (play)
palette:        dcb.b   32,0                    ; the sixteen colours found
vectors:        dc.l    0                       ; TOS's keyboard vectors
ring_head:      dc.l    0,0                     ; the ring's first byte and
                dc.w    0,0                     ; bytes, the read and write
                dc.w    0,0                     ; indices, the busy byte, the
                dc.l    0                       ; frame's length in MFP
                dc.w    0,0                     ; cycles and 1/65,536, and G
advance:        dc.l    -1                      ; the advance init returned
entries:        dc.l    0                       ; the core's init, exit and
                                                ; play, 4 bytes each
clocks:         dc.l    0                       ; the program's data: the
gs:             dc.l    0                       ; clocks, and the Gs
; The details, with bit 6 of the flags, in this order:
;
; - their first long, or 0 if the program does not have any
; - the address of the first page
; - the number of pages that fit in the memory, or 0 if the details are under
;   the list
; - the number of pages of the playing subtune
; - the page that is shown, from 1, or 0 for the list
; - bits 8 to 23 of its address
; - the first row of the details under the list
; - the indent of the later rows in a paragraph with a label
; - the row of the playing line
; - the resolution from Getrez
details:        dc.l    0
pages_at:       dc.l    0
room:           dc.w    0
pages:          dc.w    0
page:           dc.w    0
turned_to:      dc.w    0
under:          dc.w    0
indent:         dc.w    0
said_row:       dc.w    ALONE_AT
resolution:     dc.w    0
; The bands, with bit 5 of the flags, in this order:
;
; - the address of the row pointer, and that of the state byte of the core
; - the displacement of the bar column from the row
; - 2V for the frame that play does next
; - the number of lines of the bar that are left, or -1 before the display
; - the value of a constant column
; - -1 if the column is live, and 0 if it is constant
; - the low byte of the counter at the VBL
row_at:         dc.l    0
state_at:       dc.l    0
bar_at:         dc.w    0
bar_lines:      dc.w    0
lines:          dc.w    0
bar_value:      dc.b    0
bar_live:       dc.b    0
beam:           dc.b    0
                .even
accumulated:    dc.w    0
playing:        dc.w    1
pending:        dc.w    0
waiting:        dc.w    0
wide:           dc.w    40
line:           dcb.b   LINE_WIDE,0
done:           dc.b    0
over:           dc.b    0
busy:           dc.b    0
vbled:          dc.b    0
off:            dc.b    0                       ; -1 after parked has deselected
                                                ; the drives
baud:           dc.b    0                       ; the count of Timer D found
ended:          dc.b    0                       ; ends the frame timer's
                                                ; interrupt, in ISRB
unread:         dc.b    0                       ; -1 where the BIOS's buffer
                                                ; may have a key
                .even
sndh:
