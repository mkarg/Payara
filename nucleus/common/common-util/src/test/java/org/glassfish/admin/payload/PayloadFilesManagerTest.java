/*
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.
 *
 * Copyright (c) 1997-2013 Oracle and/or its affiliates. All rights reserved.
 *
 * The contents of this file are subject to the terms of either the GNU
 * General Public License Version 2 only ("GPL") or the Common Development
 * and Distribution License("CDDL") (collectively, the "License").  You
 * may not use this file except in compliance with the License.  You can
 * obtain a copy of the License at
 * https://github.com/payara/Payara/blob/main/LICENSE.txt
 * See the License for the specific
 * language governing permissions and limitations under the License.
 *
 * When distributing the software, include this License Header Notice in each
 * file and include the License file at legal/OPEN-SOURCE-LICENSE.txt.
 *
 * GPL Classpath Exception:
 * Oracle designates this particular file as subject to the "Classpath"
 * exception as provided by Oracle in the GPL Version 2 section of the License
 * file that accompanied this code.
 *
 * Modifications:
 * If applicable, add the following below the License Header, with the fields
 * enclosed by brackets [] replaced by your own identifying information:
 * "Portions Copyright [year] [name of copyright owner]"
 *
 * Contributor(s):
 * If you wish your version of this file to be governed by only the CDDL or
 * only the GPL Version 2, indicate your decision by adding "[Contributor]
 * elects to include this software in this distribution under the [CDDL or GPL
 * Version 2] license."  If you don't indicate a single choice of license, a
 * recipient has the option to distribute your version of this file under
 * either the CDDL, the GPL Version 2 or to extend the choice of license to
 * its licensees as provided above.  However, if you add GPL Version 2 code
 * and therefore, elected the GPL Version 2 license, then the option applies
 * only if the new code is made subject to such option by the copyright
 * holder.
 */

package org.glassfish.admin.payload;

import com.sun.enterprise.util.io.FileUtils;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.ListIterator;
import java.util.Properties;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.glassfish.api.admin.Payload;
import org.glassfish.api.admin.Payload.Inbound;
import org.glassfish.api.admin.Payload.Outbound;
import org.glassfish.api.admin.Payload.Part;
import org.junit.After;
import org.junit.AfterClass;
import org.junit.Assume;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Ignore;
import org.junit.Test;
import static org.junit.Assert.*;

/**
 *
 * @author tjquinn
 */
public class PayloadFilesManagerTest {

    private Logger defaultLogger = Logger.getAnonymousLogger();

    public PayloadFilesManagerTest() {
    }

    @BeforeClass
    public static void setUpClass() throws Exception {
    }

    @AfterClass
    public static void tearDownClass() throws Exception {
    }

    @Before
    public void setUp() {
    }

    @After
    public void tearDown() {
    }

    /**
     * Test of getOutputFileURI method, of class PayloadFilesManager.
     */
    @Test
    public void testGetOutputFileURI() throws Exception {
        ////System.out.println("getOutputFileURI");

        PayloadFilesManager.Temp instance = new PayloadFilesManager.Temp(Logger.getAnonymousLogger());
        try {
            String originalPath = "way/over/there/myApp.ear";
            Part testPart = PayloadImpl.Part.newInstance("text/plain", originalPath, null, "random content");
            URI result = instance.getOutputFileURI(testPart, testPart.getName());
            ////System.out.println("  " + originalPath + " -> " + result);
            assertTrue(result.toASCIIString().endsWith("/myApp.ear"));
        } finally {
            instance.cleanup();
        }

    }

    @Test
    public void testBraces() throws Exception {
        ////System.out.println("testBraces");

        final Path tmpDir = Files.createTempFile("gfpayl{braces}", "tmp");
        Files.delete(tmpDir);
        Files.createDirectory(tmpDir);

        try {
            final PayloadFilesManager instance = new PayloadFilesManager.Perm(tmpDir,
                    null, Logger.getAnonymousLogger());
            final String originalPath = "some/path";
            final Part testPart = PayloadImpl.Part.newInstance("text/plain", originalPath, null, "random content");
            final URI result = instance.getOutputFileURI(testPart, testPart.getName());
            ////System.out.println("  " + originalPath + " -> " + result);
            assertFalse(result.toASCIIString().contains("{"));
        } finally {
            PayloadFilesManagerTest.cleanup(tmpDir);
        }
    }

    @Test
    public void testDiffFilesFromSamePath() throws Exception {
        new CommonTempTest() {

            @Override
            protected void addParts(Outbound ob,
                    PayloadFilesManager instance) throws Exception {
                final Properties props = fileXferProps();
                ob.addPart("text/plain", "dir/x.txt", props, "sample data");
                ob.addPart("text/plain", "dir/y.txt", props, "y content in same temp dir as dir/x.txt");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                List<Path> files = instance.processParts(ib);
                Path parent = null;
                boolean success = true;
                // Make sure all files have the same parent - since in this test
                // they all came from the same path originally.
                for (Path f : files) {
                    ////System.out.println("  " + f.toURI().toASCIIString());
                    if (parent == null) {
                        parent = f.getParent();
                    } else {
                        success &= (parent.equals(f.getParent()));
                    }
                }
                assertTrue("Failed because the temp files should have had the same parent", success);
            }

        }.run("diffFilesFromSamePath");
    }

    @Test
    public void testSameFilesInDiffPaths() throws Exception {
        new CommonTempTest() {

            @Override
            protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                final Properties props = fileXferProps();
                ob.addPart("text/plain", "here/x.txt", props, "data from here");
                ob.addPart("text/plain", "elsewhere/x.txt", props, "data from elsewhere");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                List<Path> files = instance.processParts(ib);
                boolean success = true;
                String fileName = null;
                List<Path> parents = new ArrayList<Path>();
                for (Path f : files) {
                    if (fileName == null) {
                        fileName= f.getFileName().toString();
                    } else {
                        success &= (f.getFileName().toString().equals(fileName)) && ( ! parents.contains(f.getParent()));
                    }
                    ////System.out.println("  " + f.toURI().toASCIIString());
                }
                assertTrue("Failed because temp file names did not match or at least two had a parent in common", success);
            }

        }.run("sameFilesInDiffPaths");
    }

    @Test
    public void testLeadingSlashes() throws Exception {


        new CommonTempTest() {
            private static final String originalPath = "/here/x.txt";
            private final Path originalFile = Path.of(originalPath);

            @Override
            protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                final Properties props = fileXferProps();
                ob.addPart("application/octet-stream", originalPath, props, "data from here");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                List<Path> files = instance.processParts(ib);
                ////System.out.println("  Original: " + originalFile.toURI().toASCIIString());

                for (Path f : files) {
                    ////System.out.println("  Temp file: " + f.toURI().toASCIIString());
                    if (f.equals(originalFile)) {
                        fail("Temp file was created at original top-level path; should have been in a temp dir");
                    }
                }
            }
        }.run("testLeadingSlashes");
    }

    @Test
    public void testPathlessFile() throws Exception {
        new CommonTempTest() {

            @Override
            protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                final Properties props = fileXferProps();
                ob.addPart("application/octet-stream", "flat.txt", props, "flat data");
                ob.addPart("text/plain", "x/other.txt", props, "one level down");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                List<Path> files = instance.processParts(ib);
                boolean success = true;
                for (Path f : files) {
                    if (f.getFileName().toString().equals("flat.txt")) {
                        success &= (f.getParent().equals(instance.getTargetDir()));
                    }
                    ////System.out.println("  " + f.toURI().toASCIIString());
                }
                ////System.out.println("  Done");
                assertTrue("Flat file was not deposited in top-level temp directory", success);
            }
        }.run("testPathlessFile");
    }

//    @Test
//    public void testWindowsPath() throws Exception {
//        //System.out.println("testWindowsPath");
//        testForBadChars("C:\\Program Files\\someDir");
//    }
//
//    @Test
//    public void testNonWindowsPath() throws Exception {
//        //System.out.println("testNonWindowsPath");
//        testForBadChars("/Users/whoever/someDir");
//
//    }

    @Test
    public void simplePermanentTransferTest() throws Exception {
        final String FILE_A_PREFIX = "";
        final String FILE_A_NAME = "fileA.txt";
        final String FILE_B_PREFIX = "x/y/z";
        final String FILE_B_NAME = "fileB.txt";

        final Set<Path> desiredResults = new HashSet<Path>();

        /*
         * Create a directory into which we'll transfer some small files.
         */
        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);

        Path targetDir = null;

        try {
            /*
             * Choose the directory into which we want the PayloadFilesManager to
             * deliver the files.
             */

            targetDir = Files.createTempFile("tgt", "");
            Files.delete(targetDir);
            Files.createDirectory(targetDir);

            Files.createDirectory(origDir);

            final Path fileA = origDir.resolve(FILE_A_NAME);
            writeFile(fileA, "This is File A", "and another line");
            desiredResults.add(Paths.get(targetDir.toUri().resolve(FILE_A_PREFIX + FILE_A_NAME)));

            final Path fileB = origDir.resolve(FILE_B_NAME);
            desiredResults.add(Paths.get(targetDir.toUri().resolve(FILE_B_PREFIX + FILE_B_NAME)));
            writeFile(fileB, "Here is File B", "which has an", "additional line");
        

            new CommonPermTest() {

                @Override
                protected CommonPermTest init(Path targetDir) {
                    super.init(targetDir);

                    return this;
                }

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.attachFile(
                            "application/octet-stream",
                            URI.create(FILE_A_PREFIX + fileA.getFileName().toString()),
                            "test-xfer",
                            fileA);
                    ob.attachFile(
                            "text/plain",
                            URI.create(FILE_B_PREFIX + fileB.getFileName().toString()),
                            "test-xfer",
                            fileB);
                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    /*
                     * Extract files to where we want them.
                     */
                    instance.processParts(ib);

                    final Set<Path> missing = new HashSet<Path>();
                    for (Path f : desiredResults) {
                        if ( ! Files.exists(f)) {
                            missing.add(f);
                        }
                    }
                    assertEquals("Unexpected missing files after extraction", Collections.EMPTY_SET, missing);

                }

                @Override
                protected void cleanup() {
                    for (Path f : desiredResults) {
                        try {
                            Files.delete(f);
                        } catch (IOException e) {
                            // ignore
                        }
                    }
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.init(targetDir).run("simplePermanentTransferTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    @Test
    public void simplePermanentTransferAndRemovalTest() throws Exception {
        final String FILE_A_PREFIX = "";
        final String FILE_A_NAME = "fileA.txt";
        final String FILE_B_PREFIX = "x/y/z/";
        final String FILE_B_NAME = "fileB.txt";
        final String FILE_C_PREFIX = FILE_B_PREFIX;
        final String FILE_C_NAME = "fileC.txt";

        final Set<Path> desiredPresent = new HashSet<Path>();
        final Set<Path> desiredAbsent = new HashSet<Path>();

        /*
         * Create a directory into which we'll transfer some small files.
         */
        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);

        Path targetDir = null;

        try {
            /*
             * Choose the directory into which we want the PayloadFilesManager to
             * deliver the files.
             */

            targetDir = Files.createTempFile("tgt", "");
            Files.delete(targetDir);
            Files.createDirectory(targetDir);

            Files.createDirectory(origDir);

            final Path fileA = origDir.resolve(FILE_A_NAME);
            writeFile(fileA, "This is File A", "and another line");
            desiredPresent.add(Paths.get(targetDir.toUri().resolve(FILE_A_PREFIX + FILE_A_NAME)));

            /*
             * In this test result, we want file B to be absent after we transfer
             * it (with files A and C) and then use a second PayloadFilesManager
             * to request B's removal.
             */
            final Path fileB = origDir.resolve(FILE_B_NAME);
            desiredAbsent.add(Paths.get(targetDir.toUri().resolve(FILE_B_PREFIX + FILE_B_NAME)));
            writeFile(fileB, "Here is File B", "which has an", "additional line");

            final Path fileC = origDir.resolve(FILE_C_NAME);
            desiredPresent.add(Paths.get(targetDir.toUri().resolve(FILE_C_PREFIX + FILE_C_NAME)));
            writeFile(fileC, "Here is File C", "which has an", "additional line", "even beyond what fileB has");


            new CommonPermTest() {

                @Override
                protected CommonPermTest init(Path targetDir) {
                    super.init(targetDir);

                    return this;
                }

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.attachFile(
                            "application/octet-stream",
                            URI.create(FILE_A_PREFIX + fileA.getFileName().toString()),
                            "test-xfer",
                            fileA);
                    ob.attachFile(
                            "text/plain",
                            URI.create(FILE_B_PREFIX + fileB.getFileName().toString()),
                            "test-xfer",
                            fileB);
                    ob.attachFile(
                            "text/plain",
                            URI.create(FILE_C_PREFIX + fileC.getFileName().toString()),
                            "test-xfer",
                            fileC);
                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    /*
                     * Extract files to where we want them.
                     */
                    instance.processParts(ib);

                    /*
                     * Now ask another PayloadFilesManager to remove one of the
                     * just-extracted files.
                     */

                    Payload.Outbound ob = PayloadImpl.Outbound.newInstance();
                    ob.requestFileRemoval(
                            URI.create(FILE_B_PREFIX + FILE_B_NAME),
                            "removeTest" /* dataRequestName */,
                            null /* props */);

                    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ob.writeTo(baos);
                    baos.close();

                    final PayloadFilesManager remover =
                            new PayloadFilesManager.Perm(instance.getTargetDir(), null,
                            Logger.getAnonymousLogger());

                    final ByteArrayInputStream bais = new ByteArrayInputStream(baos.toByteArray());
                    Payload.Inbound removerIB = PayloadImpl.Inbound.newInstance("application/zip", bais);

                    remover.processParts(removerIB);

                    final Set<Path> missing = new HashSet<Path>();
                    for (Path f : desiredPresent) {
                        if ( ! Files.exists(f)) {
                            missing.add(f);
                        }
                    }
                    assertEquals("Unexpected missing files after extraction", Collections.EMPTY_SET, missing);

                    final Set<Path> unexpectedlyPresent = new HashSet<Path>();
                    for (Path f : desiredAbsent) {
                        if (Files.exists(f)) {
                            unexpectedlyPresent.add(f);
                        }
                    }
                    assertEquals("Unexpected files remain after removal request",
                            Collections.EMPTY_SET, unexpectedlyPresent);
                }

                @Override
                protected void cleanup() {
                    for (Path f : desiredPresent) {
                        try {
                            Files.delete(f);
                        } catch (IOException e) {
                            // ignore
                        }
                    }
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.init(targetDir).run("simplePermanentTransferAndRemovalTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    @Test
    public void simplePermanentDirWithNoSlashRemovalTest() throws Exception {
        final String DIR = "x/";
        final String DIR_WITH_NO_SLASH = "x";
        
        final String FILE_A_PREFIX = DIR;
        final String FILE_A_NAME = "fileA.txt";

        final Set<Path> desiredAbsent = new HashSet<Path>();
        /*
         * Create a directory into which we'll copy some small files.
         */
        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);
        Files.createDirectory(origDir);

        final Path dir = origDir.resolve(DIR);
        Files.createDirectory(dir);
        
        final Path fileA = dir.resolve(FILE_A_NAME);

        writeFile(fileA, "This is FileA", "with two lines of content");

        Path targetDir = null;

        try {
            /*
             * Choose the directory into which we want the PayloadFilesManager to
             * deliver the files.
             */

            targetDir = Files.createTempFile("tgt", "");
            Files.delete(targetDir);
            Files.createDirectory(targetDir);

            desiredAbsent.add(Paths.get(targetDir.toUri().resolve(FILE_A_PREFIX + FILE_A_NAME)));

            new CommonPermTest() {

                @Override
                protected CommonPermTest init(Path targetDir) {
                    super.init(targetDir);

                    return this;
                }

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.attachFile(
                            "application/octet-stream",
                            URI.create(DIR),
                            "test-xfer",
                            dir,
                            true /* isRecursive */);

                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    /*
                     * Extract files to where we want them.
                     */
                    instance.processParts(ib);

//                    listDir("After creation, before deletion", myTargetDir);
                    /*
                     * Now ask another PayloadFilesManager to remove a directory
                     * recursively.
                     */

                    Payload.Outbound ob = PayloadImpl.Outbound.newInstance();
                    ob.requestFileRemoval(
                            URI.create(DIR_WITH_NO_SLASH),
                            "removeTest" /* dataRequestName */,
                            null /* props */,
                            true /* isRecursive */);

                    ob.requestFileRemoval(
                            URI.create("notThere"),
                            "removeTest",
                            null,
                            true);
                    final ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    ob.writeTo(baos);
                    baos.close();

                    final PayloadFilesManager remover =
                            new PayloadFilesManager.Perm(instance.getTargetDir(), null,
                            debugLogger());

                    final ByteArrayInputStream bais = new ByteArrayInputStream(baos.toByteArray());
                    Payload.Inbound removerIB = PayloadImpl.Inbound.newInstance("application/zip", bais);

                    remover.processParts(removerIB);

//                    listDir("After deletion" , myTargetDir);

                    final Set<Path> unexpectedlyPresent = new HashSet<Path>();
                    for (Path f : desiredAbsent) {
                        if (Files.exists(f)) {
                            unexpectedlyPresent.add(f);
                        }
                    }
                    assertEquals("Unexpected files remain after removal request",
                            Collections.EMPTY_SET, unexpectedlyPresent);
                }

                @Override
                protected void cleanup() {
                    for (Path f : desiredAbsent) {
                        if (Files.exists(f)) {
                            try {
                                Files.delete(f);
                            } catch (IOException e) {
                                // ignore
                            }
                        }
                    }
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.init(targetDir).run("simplePermanentDirWithNoSlashRemovalTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    @Test
    public void recursiveReplacementTest() throws Exception {

        /*
         * Populate the target directory with a subdirectory containing a file,
         * then replace the subdirectory via a replacement request in a Payload.
         */
        final String DIR = "x/";

        final String FILE_A_PREFIX = DIR;
        final String FILE_A_NAME = "fileA.txt";

        final String FILE_B_PREFIX = DIR;
        final String FILE_B_NAME = "fileB.txt";

        final Set<Path> desiredAbsent = new HashSet<Path>();
        final Set<Path> desiredPresent = new HashSet<Path>();

        final Path targetDir = Files.createTempFile("tgt", "");
        Files.delete(targetDir);
        Files.createDirectory(targetDir);

        final Path dir = targetDir.resolve(DIR);
        Files.createDirectory(dir);

        final Path fileA = dir.resolve(FILE_A_NAME);
        writeFile(fileA, "This is FileA", "with two lines of content");

        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);
        Files.createDirectory(origDir);

        final Path origSubDir = origDir.resolve(DIR);
        Files.createDirectories(origSubDir);
        final Path fileB = origSubDir.resolve(FILE_B_NAME);
        writeFile(fileB, "This is FileB", "with yet another", "line of content");


        try {
            desiredPresent.add(Paths.get(targetDir.toUri().resolve(FILE_B_PREFIX + FILE_B_NAME)));
            desiredAbsent.add(Paths.get(targetDir.toUri().resolve(FILE_A_PREFIX + FILE_A_NAME)));

            new CommonPermTest() {

                @Override
                protected CommonPermTest init(Path targetDir) {
                    super.init(targetDir);

                    return this;
                }

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.requestFileReplacement(
                            "application/octet-stream",
                            URI.create(DIR),
                            "test-xfer",
                            null, /* props */
                            origSubDir,
                            true /* isRecursive */);

                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {

                    listDir("After creation, before deletion", myTargetDir);

                    /*
                     * Process files.
                     */
                    instance.processParts(ib);

                    listDir("After deletion" , myTargetDir);

                    final Set<Path> unexpectedlyPresent = new HashSet<Path>();
                    for (Path f : desiredAbsent) {
                        if (Files.exists(f)) {
                            unexpectedlyPresent.add(f);
                        }
                    }
                    assertEquals("Unexpected files remain after replacement request",
                            Collections.EMPTY_SET, unexpectedlyPresent);

                    final Set<Path> unexpectedlyAbsent = new HashSet<Path>();
                    for (Path f : desiredPresent) {
                        if ( ! Files.exists(f)) {
                            unexpectedlyAbsent.add(f);
                        }
                    }
                    assertEquals("Unexpected files absent after replacement request",
                            Collections.EMPTY_SET, unexpectedlyAbsent);
                }

                @Override
                protected void cleanup() {
                    for (Path f : desiredAbsent) {
                        if (Files.exists(f)) {
                            try {
                                Files.delete(f);
                            } catch (IOException e) {
                                // ignore
                            }
                        }
                    }
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.init(targetDir).run("replacementTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    private static void listDir(final String title, final Path dir) {
        ////System.out.println(title);
        listDir(dir);
        ////System.out.println();
    }

    private static void listDir(final Path dir) {
        if ( ! Files.exists(dir)) {
            //System.out.println("Directory  " + dir.getAbsolutePath() + " does not exist");
        } else {
            try (java.util.stream.Stream<Path> children = Files.list(dir)) {
                for (Path f : children.collect(java.util.stream.Collectors.toList())) {
                    if (Files.isDirectory(f)) {
                        listDir(f);
                    }
                }
            } catch (IOException e) {
                // ignore
            }
        }
    }

    @Test
    public void simplePermanentTransferDirTest() throws Exception {
        final String DIR = "x/y/z/";
        final String FILE_PREFIX = "x/y/z/";
        final String FILE_NAME = "fileB.txt";

        final Set<Path> desiredResults = new HashSet<Path>();

        /*
         * Create a directory into which we'll transfer some small files.
         */
        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);

        Path targetDir = null;

        try {
            /*
             * Choose the directory into which we want the PayloadFilesManager to
             * deliver the files.
             */

            targetDir = Files.createTempFile("tgt", "");
            Files.delete(targetDir);
            Files.createDirectory(targetDir);

            Files.createDirectory(origDir);

            /*
             * Add the directory first, then add a file in the directory.  That
             * will let us check to make sure the PayloadFileManager set the
             * lastModified time on the directory correctly.
             */
            final URI dirURI = URI.create(DIR);
            final Path dir = origDir.resolve(DIR);
            Files.createDirectories(dir);
            desiredResults.add(dir);

            final Path file = dir.resolve(FILE_NAME);
            desiredResults.add(Paths.get(targetDir.toUri().resolve(FILE_PREFIX + FILE_NAME)));
            writeFile(file, "Here is the File", "which has an", "additional line");
            final long dirCreationTime = Files.getLastModifiedTime(dir).toMillis();


            new CommonPermTest() {

                @Override
                protected CommonPermTest init(Path targetDir) {
                    super.init(targetDir);

                    return this;
                }

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.attachFile(
                            "application/octet-stream",
                            URI.create(DIR),
                            "test-xfer",
                            dir);
                    ob.attachFile(
                            "text/plain",
                            URI.create(FILE_PREFIX + file.getFileName().toString()),
                            "test-xfer",
                            file);
                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    /*
                     * Extract files to where we want them.
                     */
                    instance.processParts(ib);

                    final URI extractedDirURI = myTargetDir.toUri().resolve(dirURI);
                    final Path extractedDir = Paths.get(extractedDirURI);
                    final long extractedLastModified = Files.getLastModifiedTime(extractedDir).toMillis();

                    assertEquals("Directory lastModified mismatch after extraction",
                            dirCreationTime, extractedLastModified);

                }

                @Override
                protected void cleanup() {
                    for (Path f : desiredResults) {
                        try {
                            Files.delete(f);
                        } catch (IOException e) {
                            // ignore
                        }
                    }
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.init(targetDir).run("simplePermanentTransferDirTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    @Test
    public void simplePermanentRecursiveTransferTest() throws Exception {
        final String DIR = "x/";
        final String Y_SUBDIR = "y/";
        final String Z_SUBDIR = "z/";
        final String FILE_A_PREFIX = DIR + Y_SUBDIR;
        final String FILE_A_NAME = "fileA.txt";

        final String FILE_B_PREFIX = DIR + Y_SUBDIR + Z_SUBDIR;
        final String FILE_B_NAME = "fileB.txt";

        final Set<Path> desiredResults = new HashSet<Path>();

        /*
         * Create a directory into which we'll copy some small files.
         */
        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);
        Files.createDirectory(origDir);

        final Path dir = origDir.resolve(DIR);
        Files.createDirectory(dir);
        final Path ySubdir = dir.resolve(Y_SUBDIR);
        Files.createDirectory(ySubdir);
        final Path zSubdir = dir.resolve(Y_SUBDIR + Z_SUBDIR);
        Files.createDirectory(zSubdir);

        final Path fileA = ySubdir.resolve(FILE_A_NAME);
        final Path fileB = zSubdir.resolve(FILE_B_NAME);

        writeFile(fileA, "This is FileA", "with two lines of content");
        writeFile(fileB, "This is FileB", "with a" , "third line");

        Path targetDir = null;

        try {
            /*
             * Choose the directory into which we want the PayloadFilesManager to
             * deliver the files.
             */

            targetDir = Files.createTempFile("tgt", "");
            Files.delete(targetDir);
            Files.createDirectory(targetDir);

            desiredResults.add(Paths.get(targetDir.toUri().resolve(FILE_A_PREFIX + FILE_A_NAME)));
            desiredResults.add(Paths.get(targetDir.toUri().resolve(FILE_B_PREFIX + FILE_B_NAME)));

            /*
             * Add the original directory recursively.
             */


            new CommonPermTest() {

                @Override
                protected CommonPermTest init(Path targetDir) {
                    super.init(targetDir);

                    return this;
                }

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.attachFile(
                            "application/octet-stream",
                            URI.create("x/"),
                            "test-xfer",
                            dir,
                            true /* isRecursive */);

                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    /*
                     * Extract files to where we want them.
                     */
                    final List<Path> files = instance.processParts(ib);

                    final Set<Path> missing = new HashSet<Path>();
                    for (Path f : desiredResults) {
                        if ( ! Files.exists(f)) {
                            missing.add(f);
                        }
                    }
                    assertEquals("Unexpected missing files after extraction", Collections.EMPTY_SET, missing);


                }

                @Override
                protected void cleanup() {
                    for (Path f : desiredResults) {
                        try {
                            Files.delete(f);
                        } catch (IOException e) {
                            // ignore
                        }
                    }
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.init(targetDir).run("simplePermanentRecursiveTransferTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    @Test
    public void simplePermanentRecursiveTransferDirOnlyTest() throws Exception {
        final String DIR = "x/";
        final String Y_SUBDIR = "y/";
        final String Z_SUBDIR = "z/";

        final Set<Path> desiredResults = new HashSet<Path>();

        /*
         * Create a directory into which we'll copy some small files.
         */
        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);
        Files.createDirectory(origDir);

        final Path dir = origDir.resolve(DIR);
        Files.createDirectory(dir);
        final Path ySubdir = dir.resolve(Y_SUBDIR);
        Files.createDirectory(ySubdir);
        final Path zSubdir = dir.resolve(Y_SUBDIR + Z_SUBDIR);
        Files.createDirectory(zSubdir);

        Path targetDir = null;

        try {
            /*
             * Choose the directory into which we want the PayloadFilesManager to
             * deliver the files.
             */

            targetDir = Files.createTempFile("tgt", "");
            Files.delete(targetDir);
            Files.createDirectory(targetDir);

            desiredResults.add(Paths.get(targetDir.toUri().resolve(DIR)));
            desiredResults.add(Paths.get(targetDir.toUri().resolve(DIR + Y_SUBDIR)));
            desiredResults.add(Paths.get(targetDir.toUri().resolve(DIR + Y_SUBDIR + Z_SUBDIR)));

            /*
             * Add the original directory recursively.
             */


            new CommonPermTest() {

                @Override
                protected CommonPermTest init(Path targetDir) {
                    super.init(targetDir);

                    return this;
                }

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.attachFile(
                            "application/octet-stream",
                            URI.create(DIR),
                            "test-xfer",
                            dir,
                            true /* isRecursive */);

                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    /*
                     * Extract files to where we want them.
                     */
                    instance.processParts(ib);

                    final Set<Path> missing = new HashSet<Path>();
                    for (Path f : desiredResults) {
                        if ( ! Files.exists(f)) {
                            missing.add(f);
                        }
                    }
                    assertEquals("Unexpected missing files after extraction", Collections.EMPTY_SET, missing);


                }

                @Override
                protected void cleanup() {
                    for (Path f : desiredResults) {
                        try {
                            Files.delete(f);
                        } catch (IOException e) {
                            // ignore
                        }
                    }
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.init(targetDir).run("simplePermanentRecursiveTransferDirOnlyTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    @Test
    public void simpleTempRecursiveTransferDirOnlyTest() throws Exception {
        final String DIR = "x/";
        final String Y_SUBDIR = "y/";
        final String Z_SUBDIR = "z/";

        final List<String> desiredResultsNamePrefixes = new ArrayList<String>();

        /*
         * Create a directory into which we'll copy some small files.
         */
        final Path origDir = Files.createTempFile("pfm", "");
        Files.delete(origDir);
        Files.createDirectory(origDir);

        final Path dir = origDir.resolve(DIR);
        Files.createDirectory(dir);
        final Path ySubdir = dir.resolve(Y_SUBDIR);
        Files.createDirectory(ySubdir);
        final Path zSubdir = ySubdir.resolve(Z_SUBDIR);
        Files.createDirectory(zSubdir);

        Path targetDir = null;

        try {
            /*
             * Choose the directory into which we want the PayloadFilesManager to
             * deliver the files.
             */

            targetDir = Files.createTempFile("tgt", "");
            Files.delete(targetDir);
            Files.createDirectory(targetDir);

            desiredResultsNamePrefixes.add("/x");
            desiredResultsNamePrefixes.add("/x/y");
            desiredResultsNamePrefixes.add("/x/y/z");

            /*
             * Add the original directory recursively.
             */


            new CommonTempTest() {

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    ob.attachFile(
                            "application/octet-stream",
                            URI.create(DIR),
                            "test-xfer",
                            dir,
                            true /* isRecursive */);

                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    /*
                     * Extract files to where we want them.
                     */
                    final List<Path> files = instance.processParts(ib);

                  checkNextFile:
                    for (Path f : files) {

                        for (ListIterator<String> it = desiredResultsNamePrefixes.listIterator(); it.hasNext();) {
                            final String desiredPrefix = it.next().replace("/", java.io.File.separator);
                            if (f.toString().contains(desiredPrefix)) {
                                it.remove();
                                continue checkNextFile;
                            }
                        }
                    }

                    assertEquals("Unexpected missing files after extraction", Collections.EMPTY_LIST, desiredResultsNamePrefixes);


                }

                @Override
                protected void doCleanup() {
                    PayloadFilesManagerTest.cleanup(origDir);
                }

            }.run("simpleTempRecursiveTransferDirOnlyTest");
        } finally {
            if (targetDir != null) {
                FileUtils.whack(targetDir.toFile());
            }
        }
    }

    /*
     * FISH-14853: PayloadFilesManager must refuse to write, remove or
     * replace a file outside the manager's target directory, whether the
     * escape comes from a relative traversal in the part name or from an
     * absolute (or escaping) file-xfer-root part property.
     */

    @Test
    public void testTempRejectsRelativeTraversalOutsideTargetDir() throws Exception {
        // Temp stages into java.io.tmpdir/xfer-NNN/, so "../../" lands in the parent of java.io.tmpdir
        final Path escaped = Path.of(System.getProperty("java.io.tmpdir")).toRealPath().getParent().resolve("fish-14853-should-not-exist.txt");

        new CommonTempTest() {

            @Override
            protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                ob.addPart("application/octet-stream", "../../fish-14853-should-not-exist.txt", fileXferProps(),
                        "content that must never be written outside the staging directory");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                try {
                    instance.processParts(ib);
                    fail("Expected an IOException rejecting a part that resolves outside the target directory");
                } catch (IOException expected) {
                    assertTrue("Unexpected exception message: " + expected.getMessage(),
                            expected.getMessage() != null && expected.getMessage().contains("outside"));
                }
                assertFalse("File must not have been written outside the target directory", Files.exists(escaped));
            }

            @Override
            protected void doCleanup() {
                PayloadFilesManagerTest.cleanup(escaped);
            }

        }.run("testTempRejectsRelativeTraversalOutsideTargetDir");
    }

    /**
     * Confirms resolveOutputFile compares real (symlink-resolved) paths
     * rather than merely normalized ones.
     */
    @Test
    public void testTempRejectsEscapeViaSymlinkInsideTargetDir() throws Exception {
        final PayloadFilesManager.Temp instance = new PayloadFilesManager.Temp(Logger.getAnonymousLogger());
        final Path outsideDir = Files.createTempFile("fish14853-symlink-outside", "");
        Files.delete(outsideDir);
        Files.createDirectory(outsideDir);

        try {
            final Path linkFile = instance.getTargetDir().resolve("evil-link");
            try {
                Files.createSymbolicLink(linkFile, outsideDir);
            } catch (UnsupportedOperationException | IOException e) {
                Assume.assumeNoException("Symlinks are not creatable in this test environment", e);
            }

            final Properties props = fileXferProps();
            final Payload.Outbound ob = PayloadImpl.Outbound.newInstance();
            ob.addPart("application/octet-stream", "evil-link/fish-14853-escaped.txt", props,
                    "must not land outside the target directory via the symlink");

            final Path tempZipFile = Files.createTempFile("testzip", ".zip");
            try {
                final OutputStream os = new BufferedOutputStream(Files.newOutputStream(tempZipFile));
                ob.writeTo(os);
                os.close();

                final Payload.Inbound ib = PayloadImpl.Inbound.newInstance(
                        "application/zip", new BufferedInputStream(Files.newInputStream(tempZipFile)));
                try {
                    instance.processParts(ib);
                    fail("Expected an IOException rejecting a part that escapes the target directory via a symlink");
                } catch (IOException expected) {
                    // expected
                }
            } finally {
                Files.delete(tempZipFile);
            }

            assertFalse("File must not have been written outside the target directory via the symlink",
                    Files.exists(outsideDir.resolve("fish-14853-escaped.txt")));
        } finally {
            instance.cleanup();
            PayloadFilesManagerTest.cleanup(outsideDir);
        }
    }

    @Test
    public void testTempRejectsAbsoluteFileXferRoot() throws Exception {
        final Path outsideDir = Files.createTempFile("fish14853-outside", "");
        Files.delete(outsideDir);

        new CommonTempTest() {

            @Override
            protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                final Properties props = fileXferProps();
                props.setProperty("file-xfer-root", outsideDir.toAbsolutePath().toString());
                ob.addPart("application/octet-stream", "fish-14853-should-not-exist.txt", props,
                        "content that must never be written outside the staging directory");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                try {
                    instance.processParts(ib);
                    fail("Expected an IOException rejecting an absolute file-xfer-root");
                } catch (IOException expected) {
                    // expected
                }
                assertFalse("File must not have been written via an absolute file-xfer-root",
                        Files.exists(outsideDir.resolve("fish-14853-should-not-exist.txt")));
            }

            @Override
            protected void doCleanup() {
                PayloadFilesManagerTest.cleanup(outsideDir);
            }

        }.run("testTempRejectsAbsoluteFileXferRoot");
    }

    @Test
    public void testTempRejectsFileRemovalOutsideTargetDir() throws Exception {
        final Path victimDir = Files.createTempFile("fish14853-victim-dir", "");
        Files.delete(victimDir);
        Files.createDirectory(victimDir);
        final Path victim = victimDir.resolve("do-not-delete.txt");
        writeFile(victim, "must survive the confined file-remove attempt");

        new CommonTempTest() {

            @Override
            protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                final Properties props = new Properties();
                props.setProperty("data-request-type", "file-remove");
                props.setProperty("file-xfer-root", victimDir.toAbsolutePath().toString());
                ob.addPart("application/octet-stream", victim.getFileName().toString(), props, "placeholder");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                try {
                    instance.processParts(ib);
                    fail("Expected an IOException rejecting a file-remove part targeting an absolute file-xfer-root");
                } catch (IOException expected) {
                    // expected
                }
                assertTrue("Victim file outside the target directory must not have been deleted", Files.exists(victim));
            }

            @Override
            protected void doCleanup() {
                PayloadFilesManagerTest.cleanup(victimDir);
            }

        }.run("testTempRejectsFileRemovalOutsideTargetDir");
    }

    @Test
    public void testTempRejectsFileReplacementOutsideTargetDir() throws Exception {
        final Path victimDir = Files.createTempFile("fish14853-replace-victim-dir", "");
        Files.delete(victimDir);
        Files.createDirectory(victimDir);
        final Path victim = victimDir.resolve("do-not-overwrite.txt");
        writeFile(victim, "must survive the confined file-replace attempt");
        final byte[] originalContent = Files.readAllBytes(victim);

        new CommonTempTest() {

            @Override
            protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                final Properties props = new Properties();
                props.setProperty("data-request-type", "file-replace");
                props.setProperty("file-xfer-root", victimDir.toAbsolutePath().toString());
                ob.addPart("application/octet-stream", victim.getFileName().toString(), props, "replacement content");
            }

            @Override
            protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                try {
                    instance.processParts(ib);
                    fail("Expected an IOException rejecting a file-replace part targeting an absolute file-xfer-root");
                } catch (IOException expected) {
                    // expected
                }
                assertTrue("Victim file outside the target directory must not have been deleted", Files.exists(victim));
                assertArrayEquals("Victim file outside the target directory must not have been overwritten",
                        originalContent, Files.readAllBytes(victim));
            }

            @Override
            protected void doCleanup() {
                PayloadFilesManagerTest.cleanup(victimDir);
            }

        }.run("testTempRejectsFileReplacementOutsideTargetDir");
    }

    @Test
    public void testConfinedPermRejectsAbsoluteFileXferRoot() throws Exception {
        final Path targetDir = Files.createTempFile("fish14853-confined-tgt", "");
        Files.delete(targetDir);
        Files.createDirectory(targetDir);

        final Path outsideDir = Files.createTempFile("fish14853-confined-outside", "");
        Files.delete(outsideDir);
        Files.createDirectory(outsideDir);

        try {
            new CommonPermTest() {

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    final Properties props = fileXferProps();
                    props.setProperty("file-xfer-root", outsideDir.toAbsolutePath().toString());
                    ob.addPart("application/octet-stream", "fish-14853-should-not-exist.txt", props,
                            "content that must never escape a confined Perm manager");
                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    try {
                        instance.processParts(ib);
                        fail("Expected an IOException: a confined Perm manager must reject an absolute file-xfer-root");
                    } catch (IOException expected) {
                        // expected
                    }
                    assertFalse("File must not have been written outside the confined Perm's target directory",
                            Files.exists(outsideDir.resolve("fish-14853-should-not-exist.txt")));
                }

                @Override
                protected void cleanup() {
                }

            }.init(targetDir, true).run("testConfinedPermRejectsAbsoluteFileXferRoot");
        } finally {
            FileUtils.whack(targetDir.toFile());
            FileUtils.whack(outsideDir.toFile());
        }
    }

    /**
     * Confirms the explicit FISH-14853 opt-out, Perm.unconfined, keeps the
     * original behavior for asadmin's own client-side downloads (e.g.
     * deploy --retrieve), which legitimately rely on an absolute file-xfer-root.
     */
    @Test
    public void testUnconfinedPermStillHonoursAbsoluteFileXferRoot() throws Exception {
        final Path targetDir = Files.createTempFile("fish14853-unconfined-tgt", "");
        Files.delete(targetDir);
        Files.createDirectory(targetDir);

        final Path outsideDir = Files.createTempFile("fish14853-unconfined-outside", "");
        Files.delete(outsideDir);
        Files.createDirectory(outsideDir);

        try {
            new CommonPermTest() {

                @Override
                protected void addParts(Outbound ob, PayloadFilesManager instance) throws Exception {
                    final Properties props = fileXferProps();
                    props.setProperty("file-xfer-root", outsideDir.toAbsolutePath().toString());
                    ob.addPart("application/octet-stream", "legitimate-retrieve.txt", props,
                            "trusted client-directed content");
                }

                @Override
                protected void checkResults(Inbound ib, PayloadFilesManager instance) throws Exception {
                    instance.processParts(ib);
                    assertTrue("A non-confined Perm manager must still honour an absolute file-xfer-root",
                            Files.exists(outsideDir.resolve("legitimate-retrieve.txt")));
                }

                @Override
                protected void cleanup() {
                }

            }.init(targetDir, false).run("testUnconfinedPermStillHonoursAbsoluteFileXferRoot");
        } finally {
            FileUtils.whack(targetDir.toFile());
            FileUtils.whack(outsideDir.toFile());
        }
    }

    private static void cleanup(final Path... files) {
        boolean ok = true;
        for (Path f : files) {
            /*
             * If this is a directory we've been asked to clean up then
             * clean it recursively.
             */
            if (Files.isDirectory(f)) {
                if ( ! FileUtils.whack(f.toFile())) {
                    System.err.println("** Could not whack " + f.toAbsolutePath());
                    ok = false;
                }
            } else {
                if ( Files.exists(f)) {
                    try {
                        Files.delete(f);
                    } catch (IOException e) {
                        System.err.println("** Could not clean up " + f.toAbsolutePath());
                        ok = false;
                        FileUtils.deleteOnExit(f);
                    }
                }
            }
        }
        if ( ! ok) {
            new Exception().printStackTrace();
        }
    }
    
    private void writeFile(final Path file, final String... content) throws IOException {
        PrintStream ps = new PrintStream(Files.newOutputStream(file));
        for (String s : content) {
            ps.println(s);
        }
        ps.close();
    }

    private Properties fileXferProps() {
        final Properties props = new Properties();
        props.setProperty("data-request-type", "file-xfer");
        return props;
    }

//    private void testForBadChars(String initialPath) {
//        URI uri = null;
//        URI targetDirURI = null;
//        try {
//            PayloadFilesManager.Temp instance = new PayloadFilesManager.Temp(Logger.getAnonymousLogger());
//            uri = URI.create(initialPath.replace(File.separator, "/"));
//            targetDirURI = instance.getTargetDir().toURI();
//
//            //System.out.println("  " + initialPath + " -> " + uri.toASCIIString());
//            String uriString = targetDirURI.relativize(uri).toASCIIString();
//
//            // trim the trailing slash for the directory
//            if (uriString.endsWith("/")) {
//                uriString = uriString.substring(0, uriString.length() - 1);
//            }
//            assertFalse("path " + uriString + " still contains bad character(s)",
//                    uriString.contains("/") ||
//                    uriString.contains("\\") ||
//                    (uriString.contains(":") && File.separatorChar == '\\'));        } catch (Exception e) {
//            fail("unexpected exception " + e.getMessage());
//        }
//    }
    
    private abstract class CommonTest {
        protected final static String payloadType = "application/zip";

        protected abstract void addParts(final Payload.Outbound ob,
                final PayloadFilesManager instance) throws Exception;

        protected abstract void checkResults(final Payload.Inbound ib,
                final PayloadFilesManager instance) throws Exception;

        protected abstract PayloadFilesManager instance() throws IOException;

        protected abstract void cleanup();

        public void run(String testName) throws Exception {
            Path tempZipFile = null;

            //System.out.println(testName);


            try {
                tempZipFile = Files.createTempFile("testzip", ".zip");
                Payload.Outbound ob = PayloadImpl.Outbound.newInstance();

                addParts(ob, instance());

                OutputStream os;
                ob.writeTo(os = new BufferedOutputStream(Files.newOutputStream(tempZipFile)));
                os.close();

                Payload.Inbound ib = PayloadImpl.Inbound.newInstance(payloadType, new BufferedInputStream(Files.newInputStream(tempZipFile)));

                checkResults(ib, instance());

                cleanup();
            } finally {
                if (tempZipFile != null) {
                    Files.delete(tempZipFile);
                }
            }

        }
    }
    
    private abstract class CommonTempTest extends CommonTest {

        private List<PayloadFilesManager.Temp> tempInstances = new ArrayList<PayloadFilesManager.Temp>();

        @Override
        protected PayloadFilesManager instance() throws IOException {
            final PayloadFilesManager.Temp tempInstance = new PayloadFilesManager.Temp(Logger.getAnonymousLogger());
            tempInstances.add(tempInstance);
//            System.err.println("** Temp recording " + tempInstance.getTargetDir().getAbsolutePath());
            return tempInstance;
        }

        @Override
        protected void cleanup() {
            doCleanup();
            for (PayloadFilesManager.Temp tempInstance : tempInstances) {
//                System.err.println("** Temp cleaning " + tempInstance.getTargetDir().getAbsolutePath());
                tempInstance.cleanup();
            }
        }

        protected void doCleanup() {}
    }

    private abstract class CommonPermTest extends CommonTest {
        private PayloadFilesManager.Perm permInstance;
        protected Path myTargetDir;

        protected CommonPermTest init(final Path targetDir) {
            return init(targetDir, true);
        }

        /**
         * @param confined if true (the default for {@link #init(File)}), builds
         * a regular Perm manager, which rejects any part resolving outside
         * targetDir (FISH-14853); if false, builds one with
         * {@link PayloadFilesManager.Perm#unconfined}, which does not.
         */
        protected CommonPermTest init(final Path targetDir, final boolean confined) {
            permInstance = confined
                    ? new PayloadFilesManager.Perm(targetDir, null, debugLogger())
                    : PayloadFilesManager.Perm.unconfined(targetDir, null, debugLogger(), null);
            myTargetDir = targetDir;
//            System.err.println("** Perm creating " + permInstance.getTargetDir().getAbsolutePath());
            return this;
        }

        @Override
        protected PayloadFilesManager instance() throws IOException {
            return permInstance;
        }
    }

    /**
     * Makes it easy to turn on or off FINE-level logging in the PayloadFilesManager
     * during the tests.
     * <p>
     * Uncomment the comment lines below to turn on FINE logging for the test.
     *
     *
     * @return
     */
    private static Logger debugLogger() {
        final Logger logger = Logger.getAnonymousLogger();
        logger.setLevel(Level.FINE);
        logger.addHandler(new Handler() {

                        {
//                            this.setLevel(Level.INFO);
                            this.setLevel(Level.FINE);
                        }

                        @Override
                        public void publish(LogRecord record) {
                            //System.out.println(record.getMessage());
                        }

                        @Override
                        public void flush() {
                            //System.out.flush();
                        }

                        @Override
                        public void close() throws SecurityException {
                            // no-op
                        }
                    });
        return logger;
    }

}
