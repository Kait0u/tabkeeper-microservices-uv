package pl.kaitoudev.tabkeeper.shared.grpc.availability;

import io.grpc.ManagedChannel;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;
import lombok.Getter;
import lombok.extern.slf4j.Slf4j;

/** Owns a replaceable channel/stub pair and closes every channel it retires. */
@Slf4j
public final class GrpcStubHolder<S> implements AutoCloseable {

  /** Bounds graceful draining while allowing the clients' existing RPC deadlines to elapse. */
  private static final long CHANNEL_SHUTDOWN_TIMEOUT_SECONDS = 10;

  private final AtomicReference<ChannelAndStub<S>> channelAndStub = new AtomicReference<>();
  private final Function<ManagedChannel, S> stubFactory;
  @Getter private final String serviceId;
  @Getter private final String unavailabilityServiceId;
  private boolean closed;

  /** Creates an initially unavailable holder that takes ownership of channels passed to update. */
  public GrpcStubHolder(
      String serviceId, Function<ManagedChannel, S> stubFactory, String unavailabilityServiceId) {
    this.serviceId = serviceId;
    this.stubFactory = stubFactory;
    this.unavailabilityServiceId = unavailabilityServiceId;
    nullify();
  }

  /** Returns a snapshot of the current stub without blocking on retired-channel cleanup. */
  public S getStub() {
    ChannelAndStub<S> snapshot = this.channelAndStub.get();
    return snapshot.stub();
  }

  /** Atomically publishes a replacement and gracefully retires the previous channel. */
  public synchronized void update(ManagedChannel newChannel) {
    if (closed) {
      shutdownChannel(newChannel);
      return;
    }

    ChannelAndStub<S> current = channelAndStub.get();
    if (current != null && current.managedChannel() == newChannel) {
      return;
    }

    ChannelAndStub<S> replacement;
    try {
      replacement = new ChannelAndStub<>(newChannel, stubFactory.apply(newChannel));
    } catch (RuntimeException exception) {
      shutdownChannel(newChannel);
      throw exception;
    }

    ChannelAndStub<S> previous = channelAndStub.getAndSet(replacement);

    if (previous != null) {
      shutdownChannel(previous.managedChannel());
    }
  }

  /** Returns the current channel/stub snapshot for discovery address comparison. */
  public ChannelAndStub<S> current() {
    return this.channelAndStub.get();
  }

  /** Replaces the current channel with an unavailable placeholder, retiring the old channel. */
  public synchronized void nullify() {
    if (closed) {
      return;
    }

    ManagedChannel unavailableChannel =
        UnavailableManagedChannelFactory.createUnavailableManagedChannel(
            this.unavailabilityServiceId);

    update(unavailableChannel);
  }

  /** Idempotently closes the holder and prevents later discovery updates from reopening it. */
  @Override
  public synchronized void close() {
    if (closed) {
      return;
    }

    closed = true;
    shutdownChannel(channelAndStub.get().managedChannel());
  }

  /** Allows active calls to finish, forcing termination on timeout or thread interruption. */
  private void shutdownChannel(ManagedChannel channel) {
    log.debug("Shutting down gRPC channel for \"{}\": {}", serviceId, channel.authority());
    channel.shutdown();

    try {
      if (!channel.awaitTermination(CHANNEL_SHUTDOWN_TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
        log.warn("Forcing gRPC channel shutdown for \"{}\" after the drain timeout.", serviceId);
        channel.shutdownNow();
      }
    } catch (InterruptedException exception) {
      channel.shutdownNow();
      Thread.currentThread().interrupt();
    }
  }
}
