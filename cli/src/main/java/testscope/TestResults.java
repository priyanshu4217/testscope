package testscope;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.TreeMap;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

/**
 * Which test classes ran, read from Surefire's reports. Nested classes count as part of their outer class.
 *
 * @param nested whether any report was for a nested class
 */
record TestResults(Map<String, Result> byTest, boolean nested) {

    record Result(boolean failed, double seconds) {
        Result plus(Result other) {
            return new Result(failed || other.failed, seconds + other.seconds);
        }
    }

    /** @param since ignores reports from an older run, in milliseconds since 1970 */
    static TestResults read(Path root, long since) throws IOException {
        Map<String, Result> results = new TreeMap<>();
        boolean nested = false;
        for (Path module : Snapshot.modules(root)) {
            Path reports = module.resolve("target/surefire-reports");
            if (!Files.isDirectory(reports)) continue;
            try (DirectoryStream<Path> files = Files.newDirectoryStream(reports, "TEST-*.xml")) {
                for (Path file : files) {
                    if (Files.getLastModifiedTime(file).toMillis() < since - 2000) continue;
                    try (InputStream in = Files.newInputStream(file)) {
                        XMLStreamReader xml = XMLInputFactory.newFactory().createXMLStreamReader(in);
                        xml.nextTag(); // <testsuite>
                        String name = xml.getAttributeValue(null, "name");
                        nested |= name.contains("$");
                        boolean failed = number(xml, "failures") + number(xml, "errors") > 0;
                        results.merge(name.split("\\$")[0], new Result(failed, number(xml, "time")), Result::plus);
                    } catch (XMLStreamException e) {
                        throw new IOException("Couldn't read " + file, e);
                    }
                }
            }
        }
        return new TestResults(results, nested);
    }

    private static double number(XMLStreamReader xml, String attribute) {
        String value = xml.getAttributeValue(null, attribute);
        return value == null ? 0 : Double.parseDouble(value.replace(",", ""));
    }
}
