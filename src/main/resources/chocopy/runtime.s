
# ----------------------------------------------------------------------------
# Runtime support.
#
# Functions named $... follow the calling convention of compiled code: the
# arguments are on the stack, the last one at 0(sp), and the result is in a0.
# The other routines take their arguments in a0, a1, ... and only use the a and
# t registers.
#
# A system call (ecall) takes its number in a0 and its argument in a1.
#
# An object is: type tag, size in words, dispatch table, then its attributes.
# ----------------------------------------------------------------------------
.text

# Sets gp to the next free address and s11 to the end of the 32 MiB heap.
init_heap:
    la gp, heap_start
    li t0, 33554432
    add s11, gp, t0
    jr ra

# Copies the prototype at a0 to the heap. Returns the new object.
alloc:
    lw a1, 4(a0)
# Same, but the new object is a1 words long.
alloc2:
    slli t0, a1, 2
    add t0, gp, t0              # t0 = end of the new object
    lw t1, 4(a0)                # t1 = words to copy, at most a1
    ble t1, a1, alloc_copy
    mv t1, a1
alloc_copy:
    mv t2, gp
alloc_copy_next:
    beqz t1, alloc_done
    lw t3, 0(a0)
    sw t3, 0(t2)
    addi a0, a0, 4
    addi t2, t2, 4
    addi t1, t1, -1
    j alloc_copy_next
alloc_done:
    sw a1, 4(gp)
    mv a0, gp
    mv gp, t0
    jr ra

# Wraps the number in a0 into an int object.
box_int:
    addi sp, sp, -8
    sw ra, 4(sp)
    sw a0, 0(sp)
    la a0, $int$prototype
    jal ra, alloc
    lw t0, 0(sp)
    sw t0, 12(a0)
    lw ra, 4(sp)
    addi sp, sp, 8
    jr ra

# Turns the 0 or 1 in a0 into one of the two bool objects.
box_bool:
    bnez a0, box_true
    la a0, false_object
    jr ra
box_true:
    la a0, true_object
    jr ra

$object.__init__:
    li a0, 0
    jr ra

# print(value: object)
$print:
    lw t1, 0(sp)
    beqz t1, error_argument
    lw t0, 0(t1)
    li t2, 1
    beq t0, t2, print_int
    li t2, 2
    beq t0, t2, print_bool
    li t2, 3
    beq t0, t2, print_str
    j error_argument
print_int:
    lw a1, 12(t1)
    li a0, 1
    ecall
    j print_newline
print_bool:
    lw t0, 12(t1)
    la a1, text_true
    bnez t0, print_text
    la a1, text_false
    j print_text
print_str:
    addi a1, t1, 16
print_text:
    li a0, 4
    ecall
print_newline:
    li a1, 10
    li a0, 11
    ecall
    li a0, 0
    jr ra

# len(value: object) -> int, for strings and lists
$len:
    lw t1, 0(sp)
    beqz t1, error_argument
    lw t0, 0(t1)
    li t2, 3
    beq t0, t2, len_done
    li t2, -1
    beq t0, t2, len_done
    j error_argument
len_done:
    lw a0, 12(t1)
    jr ra

# Errors: print a message and leave with an exit code.
error_argument:
    li a1, 1
    la a0, message_argument
    j abort

# Prints the string at a0 and exits with code a1.
abort:
    mv t0, a1
    mv a1, a0
    li a0, 4
    ecall
    li a1, 10
    li a0, 11
    ecall
    mv a1, t0
    li a0, 17
    ecall

.data
text_true:
    .string "True"
text_false:
    .string "False"
message_argument:
    .string "Invalid argument"
