package org.openra2.mod.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;

final class ModDescriptorTest {

    @Test
    void storesValidatedFields() {
        ModDescriptor descriptor = new ModDescriptor("yr", "Yuri's Revenge", "0.1.0", "default");
        assertEquals("yr", descriptor.id());
        assertEquals("Yuri's Revenge", descriptor.displayName());
        assertEquals("0.1.0", descriptor.version());
        assertEquals("default", descriptor.description());
    }

    @Test
    void allowsEmptyDescriptionButNotBlankIdentity() {
        assertEquals("", new ModDescriptor("yr", "YR", "1", "").description());
        assertThrows(IllegalArgumentException.class, () -> new ModDescriptor(" ", "YR", "1", ""));
        assertThrows(NullPointerException.class, () -> new ModDescriptor("yr", "YR", "1", null));
    }
}
