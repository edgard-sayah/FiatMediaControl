package com.fiatmediacontrol.core

import org.junit.Assert.*
import org.junit.Test

class CanParserTest {
    private val parser = CanParser()
    @Test fun parsesConfirmedVolumeUp() {
        val frame = parser.parse("06 28 40 00 80 00 00 00 00 00 00 00") as CanResult.Frame
        assertEquals("06284000", frame.id)
        assertEquals(0x80, frame.payload[0])
        assertEquals(8, frame.payload.size)
    }
    @Test fun parsesCompactAndLowercase() {
        val frame = parser.parse("06284000400000a0e7fe3f20") as CanResult.Frame
        assertEquals(0x40, frame.payload[0])
        assertEquals(0xA0, frame.payload[3])
    }
    @Test fun parsesContinuousHeaderWithSpacedPayload() {
        assertTrue(parser.parse("06284000 00 80 00 A0 E7 FE 3F 20") is CanResult.Frame)
    }
    @Test fun rejectsOtherIdentifier() { assertEquals(CanResult.Ignored, parser.parse("062840010000000000000000")) }
    @Test fun usesConfiguredFilter() { assertTrue(CanParser("06284001").parse("062840010000000000000000") is CanResult.Frame) }
    @Test fun rejectsShortLongOddAndInvalidPayloads() {
        listOf("062840008000", "06284000800000000000000000", "06284000800000000000000",
            "062840008G00000000000000", "06284000 8 80 00 00 00 00 00 00 00").forEach {
            assertTrue(it, parser.parse(it) is CanResult.Fault)
        }
    }
    @Test fun rejectsNon29BitIdentifier() { assertTrue(parser.parse("FF2840000000000000000000") is CanResult.Fault) }
    @Test fun ignoresEchoesPromptAndInformationalStatus() {
        listOf("ATMA", "AT CRA 06284000", ">", "", "OK", "ELM327 v1.5", "SEARCHING...").forEach {
            assertEquals(it, CanResult.Ignored, parser.parse(it))
        }
    }
    @Test fun identifiesAdapterFaults() {
        listOf("STOPPED", "BUFFER FULL", "CAN ERROR", "?", "000 RTR", "BUS ERROR", "NO DATA", "<RX ERROR").forEach {
            assertTrue(it, parser.parse(it) is CanResult.Fault)
        }
    }
    @Test fun fragmentedPacketsAndMixedDelimiters() {
        val decoder = StreamDecoder()
        assertTrue(decoder.feed("06 28 40").isEmpty())
        assertTrue(decoder.feed(" 00 80 00 00 00 00 00 00").isEmpty())
        val tokens = decoder.feed(" 00\r\nSTOPPED\n>")
        assertEquals(3, tokens.size)
        assertTrue(parser.parse((tokens[0] as SerialToken.Line).text) is CanResult.Frame)
        assertEquals(SerialToken.Line("STOPPED"), tokens[1])
        assertEquals(SerialToken.Prompt, tokens[2])
    }
    @Test fun everyPossibleFragmentBoundaryProducesSameFrame() {
        val source = "062840008000000000000000\r\n>"
        for (split in 0..source.length) {
            val decoder = StreamDecoder()
            val tokens = decoder.feed(source.take(split)) + decoder.feed(source.drop(split))
            assertEquals(2, tokens.size)
            assertTrue(parser.parse((tokens[0] as SerialToken.Line).text) is CanResult.Frame)
        }
    }
    @Test fun singleByteFragments() {
        val decoder = StreamDecoder()
        val tokens = "062840004000000000000000\r".flatMap { decoder.feed(it.toString()) }
        assertEquals(1, tokens.size)
        assertTrue(parser.parse((tokens[0] as SerialToken.Line).text) is CanResult.Frame)
    }
    @Test fun overflowDropsEntireLineAndResynchronizes() {
        val decoder = StreamDecoder(8)
        assertEquals(listOf(SerialToken.Overflow), decoder.feed("1234567890123"))
        assertEquals(listOf(SerialToken.Line("OK"), SerialToken.Prompt), decoder.feed("garbage\rOK>"))
    }
    @Test fun emptyDelimitersProduceNoFrames() { assertEquals(listOf(SerialToken.Prompt), StreamDecoder().feed("\r\n\n>")) }
}
