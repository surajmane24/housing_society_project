#!/bin/bash
# direct.sh   Java's direct memory and the error counters of the test server, read from a helper container with a JDK; the product is not changed
. "$(dirname "$0")/env.sh"
docker run --rm --pid "container:$LOAD_PROJECT-be" --cap-add SYS_PTRACE --network "container:$LOAD_PROJECT-be" eclipse-temurin:21-jdk bash -c '
jcmd 1 VM.info 2>&1 | grep -iA6 "exception counts"; jcmd 1 VM.flags | grep -o "MaxDirectMemorySize=[0-9]*"
A=$(jcmd 1 ManagementAgent.start_local >/dev/null 2>&1; jcmd 1 VM.system_properties >/dev/null; jcmd 1 PerfCounter.print | grep -i "JMXConnectorServer.address" | head -1 | sed "s/^[^=]*=\"\(.*\)\"/\1/")
printf "%s\n" "var c=javax.management.remote.JMXConnectorFactory.connect(new javax.management.remote.JMXServiceURL(\"$A\")).getMBeanServerConnection();" "for(var o:c.queryNames(new javax.management.ObjectName(\"java.nio:type=BufferPool,*\"),null)) System.out.println(\"POOL \"+o.getKeyProperty(\"name\")+\" used=\"+c.getAttribute(o,\"MemoryUsed\")+\" count=\"+c.getAttribute(o,\"Count\"));" "/exit" > /x.jsh; jshell -s /x.jsh 2>&1 | grep -E "POOL|rror" '
