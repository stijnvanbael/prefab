package be.appify.prefab.processor.format;

import be.appify.prefab.core.format.SerializationFormat;

/** Test-only formats and plugins, registered in {@code META-INF/services}. They are never used at runtime. */
public final class StateTestFormats {
    private StateTestFormats() {
    }

    /** A format that decodes without transport metadata. */
    public static class SelfContainedFormat extends UnusedFormat {
    }

    /** A format that needs the headers of its transport to decode. */
    public static class HeaderBoundFormat extends UnusedFormat {
    }

    /** Plugin of {@link SelfContainedFormat}. */
    public static class SelfContainedPlugin implements SerializationFormatPlugin {
        @Override
        public Class<? extends SerializationFormat> formatType() {
            return SelfContainedFormat.class;
        }
    }

    /** Plugin of {@link HeaderBoundFormat}. */
    public static class HeaderBoundPlugin implements SerializationFormatPlugin {
        @Override
        public Class<? extends SerializationFormat> formatType() {
            return HeaderBoundFormat.class;
        }

        @Override
        public boolean requiresMetadata() {
            return true;
        }
    }

    abstract static class UnusedFormat implements SerializationFormat {
        @Override
        public String contentType() {
            return "text/x-test";
        }

        @Override
        public boolean binary() {
            return false;
        }

        @Override
        public Encoded encode(EncodeContext context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public Payload read(DecodeContext context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public byte[] encodeKey(EncodeKeyContext context) {
            throw new UnsupportedOperationException();
        }

        @Override
        public <K> K decodeKey(DecodeKeyContext<K> context) {
            throw new UnsupportedOperationException();
        }
    }
}
