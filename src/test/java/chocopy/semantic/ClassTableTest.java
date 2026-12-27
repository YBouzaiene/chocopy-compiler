package chocopy.semantic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import chocopy.types.ValueType;
import chocopy.types.ValueType.ClassValueType;
import chocopy.types.ValueType.ListValueType;

import org.junit.jupiter.api.Test;

class ClassTableTest {
    private final ClassTable classes = new ClassTable();
    private final ValueType a = new ClassValueType("A");
    private final ValueType b = new ClassValueType("B");
    private final ValueType c = new ClassValueType("C");

    ClassTableTest() {
        ClassInfo base = classes.add("A", classes.find("object"));
        classes.add("B", base);
        classes.add("C", base);
    }

    @Test
    void allowsSubclassesButNotSuperclasses() {
        assertTrue(classes.isAssignable(b, a));
        assertFalse(classes.isAssignable(a, b));
        assertTrue(classes.isAssignable(ValueType.INT, ValueType.OBJECT));
    }

    @Test
    void keepsListTypesUnrelated() {
        assertFalse(classes.isAssignable(new ListValueType(b), new ListValueType(a)));
        assertTrue(classes.isAssignable(new ListValueType(b), ValueType.OBJECT));
    }

    @Test
    void treatsNoneAndEmptyListSpecially() {
        assertTrue(classes.isAssignable(ValueType.NONE, a));
        assertFalse(classes.isAssignable(ValueType.NONE, ValueType.INT));
        assertTrue(classes.isAssignable(ValueType.EMPTY, new ListValueType(ValueType.INT)));
        ValueType noneList = new ListValueType(ValueType.NONE);
        assertTrue(classes.isAssignable(noneList, new ListValueType(a)));
        assertFalse(classes.isAssignable(noneList, new ListValueType(ValueType.INT)));
    }

    @Test
    void joinsToTheNearestCommonAncestor() {
        assertEquals(a, classes.join(b, c));
        assertEquals(a, classes.join(a, b));
        assertEquals(ValueType.OBJECT, classes.join(ValueType.INT, ValueType.STR));
        assertEquals(ValueType.OBJECT,
                classes.join(new ListValueType(b), new ListValueType(c)));
    }
}
