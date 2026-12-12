package pl.kaitoudev.tabkeeper.gateway.config.grpc;

import static org.assertj.core.api.Assertions.assertThat;

import io.grpc.Status;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.ProblemDetail;

/** Verifies the translation of gRPC failures into HTTP problem responses. */
@Slf4j
class GrpcExceptionHandlerTest {

  private final GrpcExceptionHandler handler = new GrpcExceptionHandler();

  /** Every gRPC status code must produce the documented HTTP status and message. */
  @ParameterizedTest(name = "gRPC {0} becomes HTTP {1}")
  @CsvSource({
    "INVALID_ARGUMENT,400,The request is invalid.",
    "UNAUTHENTICATED,401,Authentication is required.",
    "PERMISSION_DENIED,403,Access denied.",
    "NOT_FOUND,404,The requested resource was not found.",
    "ALREADY_EXISTS,409,The requested resource already exists.",
    "INTERNAL,500,Internal Server Error.",
    "UNAVAILABLE,503,The upstream service is unavailable.",
    "DEADLINE_EXCEEDED,504,The upstream service timed out.",
    "DATA_LOSS,502,An upstream service error has occurred."
  })
  void grpcStatusIsMappedToHttpStatusAndMessage(
      Status.Code grpcCode, int expectedHttpStatus, String expectedDetail) {
    log.info("Mapping gRPC status {}, expecting HTTP {}.", grpcCode, expectedHttpStatus);

    ProblemDetail problem = handler.handleGrpc(grpcCode.toStatus().asRuntimeException());

    assertThat(problem.getStatus()).isEqualTo(expectedHttpStatus);
    assertThat(problem.getDetail()).isEqualTo(expectedDetail);
  }
}
