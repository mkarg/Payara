/*
 * DO NOT ALTER OR REMOVE COPYRIGHT NOTICES OR THIS HEADER.
 *
 * Copyright (c) 2010-2013 Oracle and/or its affiliates. All rights reserved.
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
// Portions Copyright 2024 Payara Foundation and/or affiliates
package com.sun.enterprise.util.io;

import java.io.*;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.logging.Logger;

import com.sun.enterprise.universal.i18n.LocalStringsImpl;
import com.sun.enterprise.universal.io.SmartFile;
import com.sun.enterprise.util.ObjectAnalyzer;

/**
 * The hierarchy of directories above a running DAS or server instance can get
 * messy to deal with -- thus this class.  This class is a bullet-proof holder of
 * that information.
 * 
 * Instances and DAS are arranged differently:
 * 
 * examples:
 * DAS
 * domainDir = getServerDir() == C:/glassfish4/glassfish/domains/domain1
 * domainsDir = getServerParentDir() == C:/glassfish4/glassfish/domains
 * grandparent-dir is meaningless
 * 
 * Instance
 * instanceDir = getServerDir() == C:/glassfish4/glassfish/nodes/mymachine/instance1
 * agentDir = getServerParentDir() == C:/glassfish4/glassfish/nodes/mymachine
 * agentsDir = getServerGrandParentDir() == C:/glassfish4/glassfish/nodes
 *
 * Currently in all cases the name of the serverDir is the name of the server --
 * by our definition.
 *
 * THIS CLASS IS GUARANTEED THREAD SAFE
 * THIS CLASS IS GUARANTEED IMMUTABLE
 *
 * Contract:  Caller is supposed to NOT call methods on an instance of this class.
 * It's "advanced java" to be able to do that anyway.
 * I don't allow half-baked data out.  It's all or none.  The "valid" flag
 * is checked and if invalid -- all methods return null.  They don't throw an Exception
 * because the caller is not supposed to call the methods - it would just annoy
 * the caller.
 *
 * @author Byron Nevins
 * @since 3.1
 * Created: April 19, 2010
 */
public class ServerDirs {
    // do-nothing constructor
    /**
     *
     */
    public ServerDirs() {
        serverName = null;
        serverDir = null;
        agentDir = null;
        parentDir = null;
        grandParentDir = null;
        configDir = null;
        domainXml = null;
        pidFile = null;
        valid = false;
        localPassword = null;
        localPasswordFile = null;
        dasPropertiesFile = null;
        nodePropertiesFile = null;
    }

    public ServerDirs(Path leaf) throws IOException {
        if (leaf == null)
            throw new IllegalArgumentException(strings.get("ServerDirs.nullArg", "ServerDirs.ServerDirs()"));

        if (!Files.isDirectory(leaf))
            throw new IOException(strings.get("ServerDirs.badDir", leaf));

        serverDir = SmartFile.sanitize(leaf);
        serverName = serverDir.getFileName().toString();

        // note that serverDir has been "smart-filed" so we don't have to worry
        // about getParentFile() which has issues with relative paths...
        parentDir = serverDir.getParent();

        if (parentDir == null || !Files.isDirectory(parentDir))
            throw new IOException(strings.get("ServerDirs.badParentDir", serverDir));

        // grandparent dir is optional.  It can be null for DAS for instance...
        grandParentDir = parentDir.getParent();
        configDir = serverDir.resolve("config");
        domainXml = configDir.resolve("domain.xml");
        pidFile = configDir.resolve("pid");
        localPasswordFile = configDir.resolve("local-password");

        String localPasswordBuffer = null;  // need an atomic assign tor localPassword
        try (BufferedReader r = Files.newBufferedReader(localPasswordFile)) {
            localPasswordBuffer = r.readLine();
        } catch (Exception e) {
            LOGGER.fine("Error reading local password file: " + localPasswordFile);
        } finally {
            localPassword = localPasswordBuffer;
            // ignore
        }

        // bnevins May 17 -- perhaps we should have a NodeAgentDirs ???
        agentDir = parentDir.resolve("agent");
        dasPropertiesFile = parentDir.resolve("agent/config/das.properties");
        nodePropertiesFile = parentDir.resolve("agent/config/node.properties");
        valid = true;
    }

    public final String getServerName() {
        if (!valid)
            return null;

        return serverName;
    }

    /**
     * Return a message suitable for printing, not just for errors.
     * @return
     */
    public final String deletePidFile() {
        if (!valid)
            return "Internal Error: ServerDirs is in an invalid state";

        if (!Files.isRegularFile(pidFile))
            return null;

        String message = "pid file " + pidFile + " exists, removing it.";

        try {
            Files.delete(pidFile);
        }
        catch (IOException e) {
            // Hmmm... can't delete it, don't use it
            // TODO -- try to go inside it and delete the contents
            return message + "  Couldn't remove pid file";
        }
        return message;
    }

    public ServerDirs refresh() throws IOException {
        return new ServerDirs(serverDir);
    }

    // getters & setters section below
    public final Path getServerDir() {
        if (!valid)
            return null;
        return serverDir;
    }

    public final Path getAgentDir(){
         if (!valid)
            return null;
        return agentDir;
    }

    public final Path getServerParentDir() {
        if (!valid)
            return null;
        return parentDir;
    }

    public final Path getServerGrandParentDir() {
        if (!valid)
            return null;
        return grandParentDir;
    }

    public final Path getDomainXml() {
        if (!valid)
            return null;

        return domainXml;
    }

    public final Path getConfigDir() {
        if (!valid)
            return null;

        return configDir;
    }

    public final Path getPidFile() {
        if (!valid)
            return null;

        return pidFile;
    }

    public final Path getDasPropertiesFile() {
        return dasPropertiesFile;
    }

    public final Path getNodePropertiesFile() {
        return nodePropertiesFile;
    }

    public String getLocalPassword() {
        return localPassword;
    }

    public final Path getLocalPasswordFile() {
        if (!valid)
            return null;

        return localPasswordFile;
    }

    public final boolean isValid() {
        return valid;
    }

    @Override
    public String toString() {
        return ObjectAnalyzer.toString(this);
    }
    ///////////////////////////////////////////////////////////////////////////
    ///////////           All Private Below           /////////////////////////
    ///////////////////////////////////////////////////////////////////////////
    private static final Logger LOGGER = Logger.getLogger(ServerDirs.class.getName());
    private final String serverName;
    private final Path serverDir;
    private final Path parentDir;
    private final Path agentDir;
    private final Path grandParentDir;
    private final Path configDir;
    private final Path domainXml;
    private final Path pidFile;
    private final boolean valid;
    private final String localPassword;
    private final Path localPasswordFile;
    private final Path dasPropertiesFile; // this only makes sense for instances...
    private final Path nodePropertiesFile; // as does this...
    // Can be shared among classes in the package
    static final LocalStringsImpl strings = new LocalStringsImpl(ServerDirs.class);
    // root-dir/config/domain.xml
}
