; YMXR_prg.S - the program stub: a block a tool puts in front of an SNDH
; file to make a TOS program (doc/BINARIES.md). Position-independent; the
; SNDH file begins after the stub's last byte, and the tool patches the
; descriptor:
;
;   +4   'YMXT'
;   +8   the descriptor's version, 6, and 5 for a mixed-rate file
;   +10  the subtunes, a word
;   +12  flags, a word: bit 0 is zero; bit 1 plays from the VBL alone,
;        and the program ends with a message on another display than
;        colour at 50 Hz; bit 2 plays from the VBL on a colour display at
;        50 Hz; with both clear, or bit 2 on another display, the program
;        plays from the frame timer at the rate; bit 4 selects that
;        timer, which the effects of the set leave free: clear Timer C,
;        set Timer D; bit 5, with bit 1, paints the bands of each play
;        call from the HBL (below); bit 6 prints the details of each
;        subtune (below)
;   +14  the rate, a word, rows a second
;   +16  the rows to play, a long, 0 to play on until a key stops it
;   +20  the core's offset from the SNDH file's first byte, a long
;   +24  the prescaler, a word: TCDCR's nibble, 1 to 7
;   +26  the timer's count, a word: 1 to 255, or 0 for the 256 the MFP
;        counts
;   +28  the timer's rate, a word: the ticks a row is counted against
;   +30  the ring's bytes, a long, where bit 3 of the flags is set
;   +34  the frame's length from the frame timer in MFP cycles, a long,
;        where bit 3 of the flags is set
;
; With bit 3 of the flags set, the SNDH file's core is buffered
; (BINARIES.md 2.12): the ring of the bytes at +30 is the program's BSS,
; which the tool sizes to the ring and two bytes more, so the ring begins
; on an even address, and the program's data is a word a subtune, its G
; (BINARIES.md 4.11). Before each init the program writes into the ring's
; header the frame's length of the clock it plays from, the PAL VBL's
; 49,100.24 MFP cycles or the length at +34, and the subtune's G; it
; passes the header to init with the magic and calls the advance init
; returns, which fills the ring before the first tick, and its key loop
; calls the advance again to keep the ring ahead of play.
;
; The machine is claimed under Supexec: the VBL vector, the four
; timers' vectors and the enable, mask and control registers kept, every
; MFP interrupt off and every timer stopped, the core's init called, the
; rows played from the VBL or the frame timer, and the state put back once
; SPACE or ESC has stopped the program, or the rows patched in have played. A
; tune that plays its last row stops no program: it goes quiet and the
; keys are. 1 to 9 pick a subtune, and in a set the row after the banner
; lists the keys, each row under forty columns. Timer C's
; count is written back as the 192 of the system's 200 Hz, since the
; register reads as the live count and writes as the reload. The SNDH
; file's address is printed first, so that a trace can be read against
; the core's addresses (the rig, 68k/test/emu/test_ymxr.py, -hatari).
;
; The keyboard's interrupt is off with the MFP's others, so a byte the
; IKBD sends waits in its ACIA. The key loop calls TOS's routine for it,
; ikbdsys of Kbdvbase, outside an interrupt, so a tick comes at its time.
; TOS then reads each byte: a key released, which ends its repeat or its
; Shift, and a report of the mouse or a joystick. The loop reads the keys
; pressed from the BIOS, one a pass until its buffer is empty.
;
; The mouse is turned off at the chip while the program runs and set back
; to reporting where it moves before the machine is handed back. TOS reads
; what the chip has already sent between the two.
;
; With bit 5 of the flags set, the HBL plays the frame: the VBL aims the HBL vector at hbl
; and lowers the mask of the code it returns to to 1. At the first line
; where the video address counter moves, hbl paints the background red,
; plays the frame at the VBL's level and paints it yellow for 2V lines, V
; the bar column of the frame's row (SPEC.md 1.13), 0 where the subtune
; has none; the last of those lines puts back the
; background, the HBL vector the program found and the mask 3. On a
; buffered core the key loop runs the advance one frame at a time and
; writes each frame's V first, at a byte after the ring for each 32 bytes
; of it, which the slot's offset selects.
;
; With bit 6 of the flags set, the program's data ends with the details of
; each subtune (BINARIES.md 4.13): from the first even address after the Gs a
; long a subtune, the offset of its text from the first long, and the texts,
; a line feed between two paragraphs and a zero byte after the last. A
; paragraph may begin with a label, between two bytes of 1, and its rows
; after the first are indented by the label's columns. A label and the keys
; of the pages are in colour 1, red, and the playing line is in colour 2,
; green. The palette is the program's while it runs (dark), and the text is
; white on black. The program wraps a text at the words. Where every text of
; the set fits the rows under the playing line, it is written there. Where
; one is longer, a text is on the pages, screens in the memory after the BSS:
; DOWN shows the first page and each page after it, UP the page before, and
; before the first the list. A subtune selected has its pages written between
; the exit of the one before and its init, so a page is shown by the video
; base's two bytes while the tune plays. Every row is placed by the cursor's
; address and ends before the last column, so a screen keeps its rows.

GEMDOS          equ     1
BIOS            equ     13
XBIOS           equ     14
Bconstat        equ     1
Bconin          equ     2
Bconout         equ     3
CON             equ     2                       ; the BIOS's device of keys
Kbdvbase        equ     34
IKBDSYS         equ     32                      ; its vector of the keyboard
conterm         equ     $484                    ; bit 0 the key click
Getrez          equ     4
v_bas_ad        equ     $44E                    ; the screen TOS writes
VIDEO           equ     $FFFF8201               ; the screen shown: bits 16 to
                                                ; 23 of its address, and at 2
                                                ; its bits 8 to 15
Cconws          equ     9
Crawcin         equ     7
Pterm0          equ     0
Supexec         equ     38
P_DBASE         equ     16                      ; the basepage's data address
P_BBASE         equ     24                      ; the basepage's BSS address
P_BLEN          equ     28                      ; and its bytes
; A PAL VBL in MFP cycles: 2,457,600 times the 160,256 CPU cycles of a
; frame over the CPU's 8,021,247 a second, 49,100 and 15,729/65,536.
PAL_VBL         equ     49100
PAL_VBLF        equ     15729
VBL             equ     $70
HBL             equ     $68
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

; The bytes a line is built in, wide enough for the longest line either
; kind makes: a name of LIST_WIDE and the six columns before it, or a
; name of eighty columns, the row before it and the bytes that place and
; colour the two.
LINE_WIDE       equ     128

; The name a line of the list writes, at most. The list writes a name
; whole, so this is the guard on the buffer and not a width the screen
; fixes.
LIST_WIDE       equ     96

; The rows of the screen, twenty-five in every resolution.
SCREEN_ROWS     equ     25

; The rows the list of subtunes may use: the banner, the header, the
; playing line and the name under it account for the rest. A set of
; more than this is in two columns or more, so no part of it scrolls away.
LIST_ROWS       equ     18

; The row the list begins at, after the banner and the header, and the row
; of the playing line in a set of one, after the banner.
LIST_AT         equ     3
ALONE_AT        equ     1

; A page: its bytes, a multiple of the 256 the video base counts in; the
; first row of its text, after the playing line and the name; the row of
; its keys; and the row its text ends before.
PAGE            equ     32000
PAGE_AT         equ     3
KEYS_AT         equ     SCREEN_ROWS-1
PAGE_END        equ     KEYS_AT-1

; The byte before and after a label of the details.
LABEL           equ     1

; The bytes under the stack the program begins with that the pages leave
; to it.
STACK           equ     4096

; The columns the row under the playing line leaves its name: the screen's,
; less the two spaces before it and the column an auto-wrap would use.
SAYING_LESS     equ     3

stub:           bra.w   main
                dc.b    'YMXT'
                .if     ^^defined YMXR_MIXED
                dc.w    5
                .else
                dc.w    6
                .endif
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

main:           movea.l 4(sp),a0                ; the basepage's data, G a
                lea     gs(pc),a1               ; subtune, and its BSS: the
                move.l  P_DBASE(a0),(a1)        ; ring, on an even address
                btst    #6,flags+1(pc)
                beq.s   .plain
                move.l  P_DBASE(a0),d0          ; the details, after a G a
                btst    #3,flags+1(pc)          ; subtune where the file has
                beq.s   .past_gs                ; them, on an even address
                moveq   #0,d1
                move.w  subtunes(pc),d1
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
.plain:         move.l  P_BBASE(a0),d0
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
; A program that plays from the VBL alone ends on a display of another
; rate than its rows': it prints the display it needs and waits for a key.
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
; The set: its number and the name the SNDH file's '!#SN' tag names it by
; (BINARIES.md 3), a subtune an entry. A set of one has no list, since the
; banner names the tune already. A column has LIST_ROWS entries at most,
; so a longer set is in as many columns as it needs and every entry
; is on the screen; a column is the screen's width divided by their
; number, and the entries run down one column before the next.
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
; the spaces a last column leaves off the end, so a row that fills the
; screen does not move the cursor down a row of its accord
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

; Under Supexec: the palette kept and the screen's colours written, black
; under INK, INK_LABEL and INK_PLAYS. Text is colour 3 in medium resolution
; and 15 in low. In high resolution bit 0 of the first word selects the
; background, and a 0 is white text on black.
dark:           lea     COLOUR.w,a0
                lea     palette(pc),a1
                bsr.s   sixteen
                move.l  #INK_LABEL,COLOUR.w
                move.l  #INK_PLAYS<<16|INK,COLOUR+4.w
                move.w  #INK,COLOUR+30.w
                rts

; Under Supexec: the palette kept written back.
light:          lea     palette(pc),a0
                lea     COLOUR.w,a1
sixteen:        moveq   #7,d0
.two:           move.l  (a0)+,(a1)+
                dbra    d0,.two
                rts

; Where the details are written (BINARIES.md 4.13): the row after the name
; of what plays, with an empty row between the two where three rows or more
; are left after it. Where a text of the set is longer than the rows from
; there on, the texts are on pages: as many as the memory from pages_at to
; the stack has room for, on the ST's three resolutions. Where it has none,
; a text under the list ends with three points. A set of one begins on its
; first page. Every register is clobbered.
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

; Under Supexec: the machine's state kept, every MFP interrupt and timer
; stopped, the first subtune started, the keys read until the tune is
; over, the state put back.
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
                clr.b   $FFFFFA07.w
                clr.b   $FFFFFA09.w
                clr.b   $FFFFFA13.w
                clr.b   $FFFFFA15.w
                clr.b   $FFFFFA19.w
                clr.b   $FFFFFA1B.w
                clr.b   $FFFFFA1D.w
                bclr    #0,conterm.w            ; the click is a sound of the
                moveq   #$12,d0                 ; YM2149; and the mouse off
                bsr     ikbd
.before:        bsr     pressed                 ; the keys pressed before the
                bne.s   .before                 ; tune are dropped
                moveq   #1,d0
                bsr     select
.wait:          bsr     fill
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
; UP and DOWN turn the pages where the program has them, and are LEFT and
; RIGHT where it has none.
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
; The arrows walk the set and wrap at each end, so a set of any size is
; reached by them where the nine keys run out.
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
                lea     sndh(pc),a0
                jsr     4(a0)                   ; exit
; TOS reads what the chip has already sent before the mouse wakes.
.drain:         btst    #0,$FFFFFC00.w
                beq.s   .drained
                bsr     heard
                bra.s   .drain
.drained:       moveq   #8,d0                   ; the mouse on, reporting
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
                btst    #0,vbled(pc)
                bne.s   .rated
                btst    #4,flags+1(pc)
                beq.s   .rated
                move.b  #2,$FFFFFA25.w          ; and its 9,600 baud, where
.rated:                                         ; the rows run on Timer D
                move.b  (a5)+,$FFFFFA1D.w
                move.b  (a5)+,conterm.w
                moveq   #0,d0                   ; the list, where a page is
                bsr     turned                  ; shown
                move.w  (sp)+,sr
                rts

; ---------------------------------------------------------- the subtunes

; a0 the SNDH file's '!#SN' tag, or 0 where the file has none. d0 is
; clobbered. The tag block is read a tag at a time from the first, at 16
; (BINARIES.md 3.2): FRMS is a long a subtune and TIME a word, and every
; other tag, and a pad, ends at its zero byte, so the letters of a tag
; inside a title are text. The tags this reads are at even addresses.
; HDNS ends the block, and the core's first byte ends the search.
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

; a0 the name of subtune d0.w, 0 up, or 0 where the file has none to
; give. d0 and d1 are clobbered.
;
; A file that names its subtunes has the '!#SN' tag, and each name's
; offset is in the word table after it, counted from the tag's first
; byte. A file of one subtune has no such tag, and its title is the name:
; 'TITL' opens the block and its text follows, so the two are at a
; fixed place (BINARIES.md 3).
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

; d1.b and d2.b the two digits of d0.w, which is 0 to 99. d0 is
; clobbered: the set is at
; most 99 subtunes, the two digits of the '##' tag (BINARIES.md 3).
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

; The name of subtune d0.w, 0 up, into (a1), the columns the screen
; leaves it: a longer name is cut and a shorter one padded, so the line
; covers the one written over it. a1 ends past the last byte. Clobbers
; d0-d3/a0.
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

; The list's cell for subtune d0.w, 0 up, appended at (a1) and padded to
; d5.w characters, which a1 is left past: two spaces, its number 1 up,
; two spaces, and its name cut to what the column leaves. Every register
; but a1 is kept, since the row loop reads the count and the widths out
; of them across a GEMDOS call.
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
; six columns are before the name and one space after it, so a name
; reaches the width less seven, which dbra counts from one under that. A
; cell is then a character short of its column, and a row of full cells a
; character short of the screen, where a row the width of the screen
; would wrap the cursor and cost a row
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

; Subtune d0.w selected, at level 7: the one playing stopped, the
; playing line and the details written, and the subtune started. d0 and
; a0 are clobbered.
select:         move.w  #$2700,sr
                lea     playing(pc),a0
                move.w  d0,(a0)
                lea     sndh(pc),a0
                jsr     4(a0)                   ; exit: skipped where none plays
                bsr     written
                move.w  playing(pc),d0
                bsr     start
                move.w  #$2300,sr
                rts

; What the screens have of the subtune that plays: the playing line and its
; name, over the two before them at said_row, and its details, in the rows
; from under or on the pages. Where a page was shown, the first of the new
; pages is. Every register kept.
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
                lea     pages(pc),a0
                move.w  d6,(a0)
                move.w  page(pc),d0             ; the list is left shown
                beq.s   .out
                moveq   #1,d0
                bsr     turned
.out:           movem.l (sp)+,d0-d7/a0-a6
                rts

; The playing line, on row d0.w of the screen TOS writes, and its name on
; the row after it. Clobbers d0-d3/a0-a2.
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

; The line at line, which ends at (a1), written by TOS, and the colour of
; the text set after it. The BIOS writes each byte: GEMDOS uses more time
; for one, and moves the keys pressed from the BIOS's buffer to another,
; which pressed does not read. Clobbers d0-d2/a0-a2.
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

; The text at (a4) in the rows from d5.w to the one before d7.w, and the
; rest of each row cleared. a4 ends at the text left. A row is a column
; short of the screen, where an auto-wrap would cost a row. The last row of
; page d6.w ends with three points where the text goes on and the memory has
; no page after it, and so does the last row under the list, page 0. A byte
; of the keyboard is read between two rows, so the next one finds the ACIA
; empty, and unread is set for the key loop. d5 ends at d7. Clobbers
; d0-d4/a0-a3.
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

; The keys of page d6.w on its last row: UP, DOWN where the text at (a4)
; goes on and the memory has a page for it, and the two that end the
; program. Clobbers d0-d2/a0-a2.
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

; Page d0.w shown from the next frame on, 1 up, or the list, 0: the video
; base's two bytes written. A page the subtune does not have, and a program
; without pages, leave the screen as it is. Clobbers d0/a0.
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

; a0 the text of subtune d0.w, 1 up: its long of the details, an offset
; from the first; its first row has no indent. d0 is clobbered.
origin:         lea     indent(pc),a0
                clr.w   (a0)
                movea.l details(pc),a0
                subq.w  #1,d0
                add.w   d0,d0
                add.w   d0,d0
                adda.l  (a0,d0.w),a0
                rts

; The cursor's address into (a1), the first column of row d0.w. a1 ends
; past it, and d0 is clobbered.
placed:         move.b  #27,(a1)+
                move.b  #'Y',(a1)+
                add.b   #32,d0
                move.b  d0,(a1)+
                move.b  #32,(a1)+
                rts

; The colour of the text after it into (a1): 1; or 15, INK in each
; resolution, whose planes it is cut to; or bits 0 to 3 of d0.b. Clobbers
; d0.
coloured:       moveq   #'1',d0
                bra.s   colour
plain:          moveq   #'?',d0
colour:         move.b  #27,(a1)+
                move.b  #'b',(a1)+
                move.b  d0,(a1)+
                rts

; The text at (a0), to its zero byte, into (a1), which ends past it.
; Clobbers a0.
joined:         move.b  (a0)+,(a1)+
                bne.s   joined
                subq.l  #1,a1
                rts

; The text at (a0) that fits a row of d3.w columns, into (a1): to the end of
; its paragraph, or to the last space the row reaches, or a word longer than
; the row cut where the row ends. A label opens a paragraph and is shorter
; than a row; its columns are kept in indent, and the rows after the first
; of the paragraph begin with as many spaces. a0 ends at the text of the
; next row, past the line feed or the spaces, and at the zero byte after the
; last. a1 ends past the row. Clobbers d0-d2/d4/a3.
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
                suba.l  a3,a3                   ; the space the row may end
                                                ; at, or 0, and d4 the
                                                ; characters before it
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

; One digit d0.b, 0 to 9, onto the number typed, and the pause started:
; half a second in ticks at the clock's rate, which a digit after it has
; to arrive in. A set of more than nine needs two digits, and a digit is
; the whole number where no second follows it. A digit that would put the
; number past the set starts it again at that digit, so 9 in a set of
; thirteen is 9 and 1 then 3 is 13. A number no second digit can grow
; reaches the set at once, so 2 in that set starts its subtune as the key
; is read.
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

; The number typed, once the pause after its last digit has run out: the
; subtune it names started, and one outside the set left alone.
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

; The byte in the keyboard's ACIA, read by TOS's routine, which TOS calls
; with a5 at 0. Every register kept.
heard:          movem.l d0-d7/a0-a6,-(sp)
                movea.l vectors(pc),a0
                movea.l IKBDSYS(a0),a0
                suba.l  a5,a5
                jsr     (a0)
                movem.l (sp)+,d0-d7/a0-a6
                rts

; d0.b, and the flags of it: the scan code of the next key pressed in the
; BIOS's buffer, 0 where the buffer is empty.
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

; One byte to the keyboard chip, d0.b, once its ACIA accepts one.
ikbd:           btst    #1,$FFFFFC00.w
                beq.s   ikbd
                move.b  d0,$FFFFFC02.w
                rts

; d0.w the subtune: this one started and its clock armed, at level 7: the
; VBL or the frame timer, as clock below reads the flags word and the
; display. The one before has had its exit (select). The rows left to play,
; their mark and a number half typed keep their values, since a subtune
; that ends starts the next one.
start:
                lea     over(pc),a0
                clr.b   (a0)
                bsr     clock
                lea     sndh(pc),a0
                btst    #3,flags+1(pc)
                bne.s   .ring
                jsr     (a0)                    ; init
                bra.s   .inited
; The ring's header in a4 with the magic in d1 and d2, a0 to a3 -1 for no
; callbacks, and the advance's address kept from a0, or -1 where init
; reads no tune. Before init the header has the frame's length of the
; clock, 0 for 2,457,600 over each subtune's rate in a mixed-rate file,
; and the subtune's G, the word d0 counts to in the program's data.
.ring:          movem.l d1-d2/a0-a5,-(sp)
                movea.l a0,a5
                lea     ring_head+16(pc),a4
                .if     ^^defined YMXR_MIXED
                clr.l   (a4)+
                clr.w   (a4)+
                .else
                move.l  length(pc),(a4)+        ; the frame timer's
                clr.w   (a4)+
                btst    #0,vbled(pc)
                beq.s   .g
                move.l  #PAL_VBL,-6(a4)
                move.w  #PAL_VBLF,-2(a4)
.g:
                .endif
                movea.l gs(pc),a1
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
; The advance fills the ring at once, at level 7, so that the ring is full
; at the first tick after the start (BINARIES.md 4.7 step 2).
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
; The frame timer: Timer D where bit 4 of the flags is set, and Timer C
; otherwise. The VBL vector is written with vbl_none, the count of rows
; begins again, the vector is written with the handler, the count and the
; prescaler are written, the other timer's bits of TCDCR as they are, the
; pending bit is cleared, and the interrupt is enabled and unmasked.
.timer:         lea     vbl_none(pc),a0
                move.l  a0,VBL.w
                lea     accumulated(pc),a0
                clr.w   (a0)
                move.w  prescaler(pc),d0
                btst    #4,flags+1(pc)
                bne.s   .timer_d
                lea     timer_c(pc),a0
                move.l  a0,$114.w
                move.b  counted+1(pc),$FFFFFA23.w
                lsl.b   #4,d0
                andi.b  #$0F,$FFFFFA1D.w
                or.b    d0,$FFFFFA1D.w
                bclr    #5,$FFFFFA0D.w
                bset    #5,$FFFFFA09.w
                bset    #5,$FFFFFA15.w
                rts
.timer_d:       lea     timer_d(pc),a0
                move.l  a0,$110.w
                move.b  counted+1(pc),$FFFFFA25.w
                andi.b  #$F0,$FFFFFA1D.w
                or.b    d0,$FFFFFA1D.w
                bclr    #4,$FFFFFA0D.w
                bset    #4,$FFFFFA09.w
                bset    #4,$FFFFFA15.w
                rts

; The clock of a start into vbled: 1 for the VBL, where bit 1 or bit 2 of
; the flags word is set and the display is colour at 50 Hz: the shifter's
; resolution low or medium, bit 1 of $FF8260 clear, and bit 1 of the sync
; mode at $FF820A set; 0 for the frame timer. Every register kept.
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

; The main loop's share of a buffered core: the advance called for as
; many frames as the ring has room for. Every register kept.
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

; The advance in a0 one frame at a time, each frame's V first at its
; slot's byte after the ring, until the ring is full: value counts 2V, and
; the byte is V, which shown doubles. Every register kept.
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

; The bar column of the subtune that starts (SPEC.md 1.13), with bit 5 of
; the flags set: where the workspace has the row pointer, its state block's
; long at 8 (DTX abi.md 3), and the column's displacement from it, its
; slot times N; or its value where the column is constant (DTX SPEC.md 2.4
; to 2.6), and 0 where bit 4 of the bound tune's byte 10 is clear. The workspace is the core's address plus the offset at 32,
; rounded up to a long, and the state block is at the core's word at 20
; in it (BINARIES.md 2.2). Every register kept.
locate:         btst    #5,flags+1(pc)
                beq.w   .none
                movem.l d0-d2/a0-a3,-(sp)
                lea     sndh(pc),a1
                adda.l  core(pc),a1             ; the core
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
                movea.l (a0),a0                 ; the bound tune
                lea     bar_value(pc),a3
                sf      (a3)
                btst    #4,10(a0)               ; the bar column (1.2)
                beq.s   .zero
                adda.l  20(a0),a2               ; its table
                move.w  8(a2),d1                ; C
                subq.w  #1,d1                   ; the bar column, the last
                lea     24(a2),a0               ; the column map, at 8 of the
                cmp.b   #5,3(a2)                ; payload, and behind D
                bcs.s   .map                    ; under DTX5 and DTX6
                addq.l  #2,a0
.map:           lea     bar_live(pc),a3
                moveq   #0,d0
                move.b  (a0,d1.w),d0
                cmp.b   #$FF,d0
                beq.s   .constant
                mulu    16(a2),d0               ; its slot times N
                st      (a3)
                lea     bar_at(pc),a3
                move.w  d0,(a3)
                bra.s   .out
.zero:          lea     bar_live(pc),a3
                sf      (a3)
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

; 2V into d0.w of the frame play runs next: 0 where the core plays no
; tune or has played its last row, where a buffered core keeps the slot of
; the end of the tune at the read index; on a buffered core the byte of
; the slot at the read index, and the row's (value) where the ring is
; empty and play runs the advance; otherwise the row's. Every other
; register kept.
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

; 2V into d0.w, V the bar column of the row play reads next: the
; constant, or the byte at the column's displacement from the row
; pointer; 0 where the core plays no tune or has played its last row.
; Every other register kept.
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

; The first VBL after a start: the vector aimed at vbl, and a return. The
; 68000 acknowledges a VBL that comes while a start runs at level 7 as
; the level drops, part way through a frame, so the first row plays at
; the VBL after this one, at the start of a frame (doc/BINARIES.md 4.7).
vbl_first:
                move.l  a0,-(sp)
                lea     vbl(pc),a0
                btst    #5,flags+1(pc)
                beq.s   .aim
                lea     vbl_bands(pc),a0
.aim:           move.l  a0,VBL.w
                movea.l (sp)+,a0
                rte

; The VBL: one row a frame.
vbl:
                bsr     tick
                rte

; The VBL with bit 5 of the flags set: a bar the masked HBL left counting
; ends with the background put back; 2V of the frame play runs next is
; read (shown), the counter's low byte kept, the HBL vector aimed at hbl,
; and the mask of the code the VBL returns to lowered to 1, where that
; code is outside hbl, at mask 3 or 1.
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
.out:           movem.l (sp)+,d0/a0
                rte

; The HBL with bit 5 of the flags set. Before the display: at the first
; line where the counter has moved, the frame played at level 4, where a
; VBL waits for the call, between the two bands (banded), and the 2V lines
; the VBL read installed. Each line after it counts one down, and the last
; puts back the background, the HBL vector the program found and the mask
; 3 of the code under it.
hbl:            movem.l d0/a0,-(sp)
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
                move.w  #$2400,sr
                bsr     banded
                lea     lines(pc),a0
                move.w  bar_lines(pc),(a0)
                beq.s   .end
                bra.s   .out

; The VBL while the frame timer plays: a return. TOS's handler reads
; Timer C's data register in a loop until it changes, as a delay of its
; floppy routine, and a tune that stops Timer C keeps the processor in
; that loop at level 4 (doc/BINARIES.md 4.7).
vbl_none:       rte

; One call of the core's play, and the program's counts. The rows asked
; for, counted down in the descriptor, run out and the program is done; a
; tune that plays its last row does not end the program, and the core's
; play leaves every register as it is after that row, so a subtune that
; ends leaves the keys to pick another. Every register kept. A core with
; the raster monitor in marks each tick (the player, doc/performance.md)
; on the screen this program clears every run.
;
; The call after a tune's last row plays no row: bit 1 of the core's state
; byte marks it (BINARIES.md 2.4). In a set it sets over and is left out of
; the rows. The key loop reads the mark and starts the next subtune, since
; starting one calls the core's exit and init and arms the clock, which no
; handler does to itself. A set of one has no next, so its tune goes quiet
; where it ends, and every call counts as a row, which ends the program.
tick:
                movem.l d0-d7/a0-a6,-(sp)
                lea     waiting(pc),a0          ; the pause after a digit,
                tst.w   (a0)                    ; which the key loop reads
                beq.s   .paused
                subq.w  #1,(a0)
.paused:        move.b  done(pc),d0
                bne.s   tick_out
                lea     sndh(pc),a1
                jsr     8(a1)
tick_counts:
                .if     ^^defined YMXR_MIXED
                adda.l  core(pc),a1
                tst.b   -2(a1)                  ; the clock called play
                beq.s   tick_out
                .else
                move.w  subtunes(pc),d0
                cmp.w   #1,d0
                bls.s   .row
                adda.l  core(pc),a1
                .endif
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
tick_out:       movem.l (sp)+,d0-d7/a0-a6
                rts

; tick with the bands: the background red for the call of play alone and
; yellow after it, then the counts of tick.
banded:
                movem.l d0-d7/a0-a6,-(sp)
                lea     waiting(pc),a0
                tst.w   (a0)
                beq.s   .paused
                subq.w  #1,(a0)
.paused:        move.b  done(pc),d0
                bne.s   tick_out
                lea     sndh(pc),a1
                move.w  #BAND_PLAY,COLOUR.w
                jsr     8(a1)
                move.w  #BAND_BAR,COLOUR.w
                bra.s   tick_counts

; The frame timer, the descriptor's ticks times a second: the rate counted
; against that figure, a row for every one of it the count reaches and
; the remainder carried. The tool arms the timer at a multiple of the rate
; (BINARIES.md 4.10), so a row lands every few ticks and the count returns
; to zero. The interrupt is ended first and the level lowered so that the
; effects' timers tick through the row; a tick of this timer that lands
; inside the row adds its rate to the count and plays no row, and the row's
; caller, or the next tick, plays what the count has reached. The count is
; moved in single instructions below the level, which a tick cannot split.
; Timer D has a separate end of interrupt before the handler of Timer C.
timer_d:        bclr    #4,$FFFFFA11.w
                bra.s   row_tick
timer_c:        bclr    #5,$FFFFFA11.w
row_tick:       move.l  a0,-(sp)
                move.w  d0,-(sp)
                lea     accumulated(pc),a0
                move.w  (a0),d0
                add.w   rate(pc),d0
                cmp.w   ticked(pc),d0
                bcs.s   .kept
                tas     busy-accumulated(a0)
                bne.s   .kept                   ; inside a row
                move.w  d0,(a0)
                move.w  #$2500,sr
.row:           move.w  ticked(pc),d0
                sub.w   d0,(a0)
                bsr     tick
                cmp.w   (a0),d0
                bls.s   .row
                lea     busy(pc),a0
                clr.b   (a0)
                bra.s   .out
.kept:          move.w  d0,(a0)
.out:           move.w  (sp)+,d0
                movea.l (sp)+,a0
                rte

clear:          dc.b    27,"E",0                ; VT52: the screen cleared
; The banner, a row, and in a set the row of the keys that select a subtune
; and an empty one. The version is the first of pom.xml, the release's
; (BinariesTest).
text:           dc.b    "YMXR 0.42.0 at $"
hex:            dc.b    "00000000"
                dc.b    ", SPACE ends",13,10,0
picks:          dc.b    "LEFT, RIGHT or a number"
picks_a:        dc.b    " picks a tune",13,10,13,10,0
needs:          dc.b    13,10,"This tune needs a 50 Hz colour display",13,10
                dc.b    "Any key ends the program",13,10,0
plays:          dc.b    "playing ",0
; The keys of the pages: DOWN on the row of the list's keys, over the end
; of its text, and what the last row of a page is joined of.
turns:          dc.b    27,"Y",32+1,32+picks_a-picks,27,"b1, DOWN for notes",27,"b?",0
turns_one:      dc.b    27,"Y",32+ALONE_AT+3,32,27,"b1DOWN for notes",27,"b?",0
to_list:        dc.b    "UP list, ",0
to_back:        dc.b    "UP back, ",0
to_more:        dc.b    "DOWN more, ",0
to_end:         dc.b    "SPACE or ESC ends",0
unnamed:        dc.b    "subtune",0
digits:         dc.b    "0123456789ABCDEF"
                .even
saved:          dcb.b   36,0
palette:        dcb.b   32,0                    ; the sixteen colours found
vectors:        dc.l    0                       ; TOS's keyboard vectors
ring_head:      dc.l    0,0                     ; the ring's first byte and
                dc.w    0,0                     ; bytes, the read and write
                dc.w    0,0                     ; indices, the busy byte, the
                dc.l    0                       ; frame's length in MFP
                dc.w    0,0                     ; cycles and 1/65,536, and G
advance:        dc.l    -1                      ; the advance init returned
gs:             dc.l    0                       ; the program's data
; The details, bit 6 of the flags: their first long, 0 where the program
; has none; the first page's address; the pages the memory has room for, 0
; where the details are under the list; the pages of the subtune that
; plays; the one shown, 1 up, and 0 the list; bits 8 to 23 of its address;
; the first row of the details under the list; the indent of the rows
; after the first of a paragraph with a label; the row of the
; playing line; and Getrez's resolution.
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
; The bands, bit 5 of the flags: the addresses of the row pointer and of
; the core's state byte; the bar column's displacement from the row; 2V
; of the frame play runs next; the lines of the bar left, -1 before the
; display; a constant column's value; -1 where the column is live and 0
; where it is constant; and the counter's low byte at the VBL.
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
unread:         dc.b    0                       ; -1 where the BIOS's buffer
                                                ; may have a key
                .even
sndh:
