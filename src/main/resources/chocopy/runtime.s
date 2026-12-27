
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
    bgtu t0, s11, error_memory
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

# input() -> str: the next line including its newline, or "" at the end.
$input:
    addi sp, sp, -8
    sw ra, 4(sp)
    li a0, 18                   # read a line into the simulator, a0 = its length
    ecall
    addi a0, a0, 1              # plus the newline; at the end of input a0 was -1
    sw a0, 0(sp)
    jal ra, new_str
    lw a2, 0(sp)
    beqz a2, input_done
    addi a1, a0, 16
    mv a3, a0
    li a0, 8                    # copy a2 characters of the line to a1
    ecall
    mv a0, a3
input_done:
    lw ra, 4(sp)
    addi sp, sp, 8
    jr ra

# A string of length a0, filled with zero bytes up to its last word.
new_str:
    addi sp, sp, -8
    sw ra, 4(sp)
    sw a0, 0(sp)
    srli a1, a0, 2
    addi a1, a1, 5              # 4 words of header and length, then the bytes
    la a0, $str$prototype
    jal ra, alloc2
    lw t0, 0(sp)
    sw t0, 12(a0)
    lw t1, 4(a0)
    slli t1, t1, 2
    add t1, a0, t1
    sw zero, -4(t1)             # the terminator and the padding after it
    lw ra, 4(sp)
    addi sp, sp, 8
    jr ra

# The one-character string s[i] for the string a0 and the index a1.
str_char:
    lw t0, 12(a0)
    bltu a1, t0, str_char_inside
    j error_index
str_char_inside:
    addi sp, sp, -8
    sw ra, 4(sp)
    add t0, a0, a1
    lbu t0, 16(t0)
    sw t0, 0(sp)
    li a0, 1
    jal ra, new_str
    lw t0, 0(sp)
    sw t0, 16(a0)               # the character and three zero bytes
    lw ra, 4(sp)
    addi sp, sp, 8
    jr ra

# The concatenation of the strings a0 and a1.
str_concat:
    addi sp, sp, -12
    sw ra, 8(sp)
    sw a0, 4(sp)
    sw a1, 0(sp)
    lw t0, 12(a0)
    lw t1, 12(a1)
    add a0, t0, t1
    jal ra, new_str
    addi t2, a0, 16             # t2 = where the next character goes
    lw a1, 4(sp)
    li a2, 0                    # which of the two strings is being copied
str_concat_string:
    lw t0, 12(a1)
    addi a1, a1, 16
str_concat_next:
    beqz t0, str_concat_copied
    lbu t1, 0(a1)
    sb t1, 0(t2)
    addi a1, a1, 1
    addi t2, t2, 1
    addi t0, t0, -1
    j str_concat_next
str_concat_copied:
    bnez a2, str_concat_done
    li a2, 1
    lw a1, 0(sp)
    j str_concat_string
str_concat_done:
    lw ra, 8(sp)
    addi sp, sp, 12
    jr ra

# 1 if the strings a0 and a1 are equal, else 0.
str_equals:
    lw t0, 12(a0)
    lw t1, 12(a1)
    bne t0, t1, str_differ
str_equals_next:
    beqz t0, str_same
    lbu t1, 16(a0)
    lbu t2, 16(a1)
    bne t1, t2, str_differ
    addi a0, a0, 1
    addi a1, a1, 1
    addi t0, t0, -1
    j str_equals_next
str_same:
    li a0, 1
    jr ra
str_differ:
    li a0, 0
    jr ra

# A new list with the elements of the list a0 followed by those of the list a1.
list_concat:
    beqz a0, error_none
    beqz a1, error_none
    addi sp, sp, -16
    sw ra, 12(sp)
    sw a0, 8(sp)
    sw a1, 4(sp)
    lw t0, 12(a0)
    lw t1, 12(a1)
    add t0, t0, t1
    sw t0, 0(sp)
    addi a1, t0, 4
    la a0, $list$prototype
    jal ra, alloc2
    lw t0, 0(sp)
    sw t0, 12(a0)
    addi t2, a0, 16
    lw a1, 8(sp)
    li a2, 0
list_concat_list:
    lw t0, 12(a1)
    addi a1, a1, 16
list_concat_next:
    beqz t0, list_concat_copied
    lw t1, 0(a1)
    sw t1, 0(t2)
    addi a1, a1, 4
    addi t2, t2, 4
    addi t0, t0, -1
    j list_concat_next
list_concat_copied:
    bnez a2, list_concat_done
    li a2, 1
    lw a1, 4(sp)
    j list_concat_list
list_concat_done:
    lw ra, 12(sp)
    addi sp, sp, 16
    jr ra

# A copy of the list a0 of numbers or booleans, each wrapped by the routine a1.
box_list:
    bnez a0, box_list_copy
    jr ra                       # None stays None
box_list_copy:
    addi sp, sp, -20
    sw ra, 16(sp)
    sw a0, 12(sp)               # the old list
    sw a1, 8(sp)                # the wrapping routine
    lw a1, 4(a0)
    la a0, $list$prototype
    jal ra, alloc2
    sw a0, 4(sp)                # the new list
    lw t0, 12(sp)
    lw t1, 12(t0)
    sw t1, 12(a0)
    sw zero, 0(sp)              # the position
box_list_next:
    lw t0, 0(sp)
    lw t1, 12(sp)
    lw t2, 12(t1)
    bge t0, t2, box_list_done
    slli t0, t0, 2
    add t1, t1, t0
    lw a0, 16(t1)
    lw t1, 8(sp)
    jalr ra, t1, 0
    lw t0, 0(sp)
    slli t1, t0, 2
    lw t2, 4(sp)
    add t2, t2, t1
    sw a0, 16(t2)
    addi t0, t0, 1
    sw t0, 0(sp)
    j box_list_next
box_list_done:
    lw a0, 4(sp)
    lw ra, 16(sp)
    addi sp, sp, 20
    jr ra

# Errors: print a message and leave with an exit code.
error_argument:
    li a1, 1
    la a0, message_argument
    j abort

error_division:
    li a1, 2
    la a0, message_division
    j abort
error_index:
    li a1, 3
    la a0, message_index
    j abort
error_none:
    li a1, 4
    la a0, message_none
    j abort
error_memory:
    li a1, 5
    la a0, message_memory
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
message_division:
    .string "Division by zero"
message_index:
    .string "Index out of bounds"
message_none:
    .string "Operation on None"
message_memory:
    .string "Out of memory"
