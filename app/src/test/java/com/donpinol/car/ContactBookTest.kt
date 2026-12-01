package com.donpinol.car

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ContactBookTest {
    private val book = listOf(Contact("Mamá", "+50588881111"), Contact("Marvin", "88882222"), Contact("Marvin Pérez", "88883333"), Contact("Jefe", "22223333"))

    @Test fun normalizaNombres() {
        assertEquals("mama", ContactBook.normalize("Mamá"))
        assertEquals("mama", ContactBook.normalize("mi mamá"))
        assertEquals("mama", ContactBook.normalize("A Mamá!"))
        assertEquals("juan perez", ContactBook.normalize("  Juan   Pérez "))
    }
    @Test fun encuentraPorNombreExacto() {
        assertEquals("+50588881111", ContactBook.find(book, "mi mamá")?.number)
        assertEquals("22223333", ContactBook.find(book, "el jefe")?.number)
        assertEquals("88882222", ContactBook.find(book, "Marvin")?.number)
    }
    @Test fun parcialSoloSiEsUnico() {
        assertEquals("88883333", ContactBook.find(book, "Marvin Pérez")?.number)
        assertEquals("88881111".let { "+50588881111" }, ContactBook.find(listOf(Contact("Mamá Rosa", "+50588881111")), "mamá")?.number)
        // "mar" no es nombre ni está contenido de forma única: no se llama a nadie
        assertNull(ContactBook.find(book, "mar"))
    }
    @Test fun sinContactoNoLlama() {
        assertNull(ContactBook.find(book, "Carlos"))
        assertNull(ContactBook.find(book, ""))
        assertNull(ContactBook.find(emptyList(), "mamá"))
    }
    @Test fun limpiaNumeros() {
        assertEquals("88881111", ContactBook.cleanNumber(" 8888-1111 "))
        assertEquals("+50588881111", ContactBook.cleanNumber("+505 8888 1111"))
        assertNull(ContactBook.cleanNumber("123"))
        assertNull(ContactBook.cleanNumber("abc"))
    }
    @Test fun sanitizaLoQueLlegaPorVoz() {
        assertEquals("mamá", ContactBook.sanitizeSpoken("mamá"))
        assertEquals("Juan Pérez", ContactBook.sanitizeSpoken("Juan Pérez;123"))
        assertEquals(30, ContactBook.sanitizeSpoken("a".repeat(80)).length)
    }
    @Test fun guardaYLeeLaLista() {
        val text = ContactBook.serialize(book)
        val back = ContactBook.parse(text)
        assertEquals(4, back.size)
        assertEquals("Marvin Pérez", back[2].name)
        assertEquals("88883333", back[2].number)
        assertEquals(0, ContactBook.parse(null).size)
        assertEquals(0, ContactBook.parse("sin barra\n|123456\nnombre|12").size)
    }
}
