package com.smarthelpdesk.testsupport;

import com.github.dockerjava.api.command.InspectContainerResponse;
import java.util.Map;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.images.builder.Transferable;
import org.testcontainers.utility.DockerImageName;

/**
 * A single-node Kafka (KRaft, no ZooKeeper) from the official apache/kafka image, configured like the broker in
 * docker-compose.yml.
 *
 * Testcontainers' own KafkaContainer helper does not work with apache/kafka:3.9.0 (it produces
 * "advertised.listeners cannot use the nonroutable meta-address 0.0.0.0"), so this class does the one tricky
 * part itself: the port Docker maps to 9092 is random and only known AFTER the container started, but the broker
 * must advertise exactly that port. So the container waits for a file, we write the advertised address into it
 * once the port is known, and only then does the broker start.
 */
public final class ApacheKafkaContainer extends GenericContainer<ApacheKafkaContainer> {

    private static final int KAFKA_PORT = 9092;
    private static final String ADVERTISED_FILE = "/tmp/advertised-listeners";

    public ApacheKafkaContainer(String image) {
        super(DockerImageName.parse(image));
        withExposedPorts(KAFKA_PORT);
        withEnv(Map.of(
                "KAFKA_NODE_ID", "1",
                "KAFKA_PROCESS_ROLES", "broker,controller",
                "KAFKA_LISTENERS", "PLAINTEXT://:" + KAFKA_PORT + ",CONTROLLER://:9093",
                "KAFKA_LISTENER_SECURITY_PROTOCOL_MAP", "CONTROLLER:PLAINTEXT,PLAINTEXT:PLAINTEXT",
                "KAFKA_CONTROLLER_LISTENER_NAMES", "CONTROLLER",
                "KAFKA_CONTROLLER_QUORUM_VOTERS", "1@localhost:9093",
                "KAFKA_OFFSETS_TOPIC_REPLICATION_FACTOR", "1",
                "KAFKA_TRANSACTION_STATE_LOG_REPLICATION_FACTOR", "1",
                "KAFKA_TRANSACTION_STATE_LOG_MIN_ISR", "1",
                "KAFKA_GROUP_INITIAL_REBALANCE_DELAY_MS", "0"));
        withCommand("sh", "-c",
                "while [ ! -f " + ADVERTISED_FILE + " ]; do sleep 0.1; done; "
                        + "export KAFKA_ADVERTISED_LISTENERS=$(cat " + ADVERTISED_FILE + "); "
                        + "exec /etc/kafka/docker/run");
        waitingFor(Wait.forLogMessage(".*Transitioning from RECOVERY to RUNNING.*", 1));
    }

    /** Runs right after Docker started the container and before we wait for the broker: the port is known now. */
    @Override
    protected void containerIsStarting(InspectContainerResponse containerInfo) {
        String advertised = "PLAINTEXT://" + getHost() + ":" + getMappedPort(KAFKA_PORT);
        copyFileToContainer(Transferable.of(advertised), ADVERTISED_FILE);
    }

    public String getBootstrapServers() {
        return getHost() + ":" + getMappedPort(KAFKA_PORT);
    }
}
