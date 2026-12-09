package tn.esprit.pi5eme.learning.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import tn.esprit.pi5eme.dto.ApiResponse;
import tn.esprit.pi5eme.learning.dto.request.EnrollmentRequest;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.PathCertificateResponse;
import tn.esprit.pi5eme.learning.service.CertificatePdfService;
import tn.esprit.pi5eme.learning.service.LearningCertificationServiceImpl;
import tn.esprit.pi5eme.learning.service.LessonServiceImpl;
import tn.esprit.pi5eme.learning.service.PathServiceImpl;

import java.util.List;

@RestController
@RequestMapping("/api/learning")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class LearningPathController {

    private final PathServiceImpl pathService;
    private final LessonServiceImpl lessonService;
    private final LearningCertificationServiceImpl certificationService;
    private final CertificatePdfService certificatePdfService;

    @GetMapping("/paths")
    public ResponseEntity<ApiResponse<List<LearningPathResponse>>> getAvailablePaths() {
        List<LearningPathResponse> paths = pathService.getAvailablePaths();
        return ResponseEntity.ok(ApiResponse.success("Learning paths retrieved successfully", paths));
    }

    @GetMapping("/paths/{id}")
    public ResponseEntity<ApiResponse<LearningPathResponse>> getPathById(@PathVariable Long id) {
        LearningPathResponse path = pathService.getPathById(id);
        return ResponseEntity.ok(ApiResponse.success("Path details retrieved successfully", path));
    }

    @GetMapping("/paths/{id}/certificate")
    public ResponseEntity<ApiResponse<PathCertificateResponse>> getPathCertificate(@PathVariable Long id) {
        PathCertificateResponse certificate = certificationService.getCertificate(id);
        return ResponseEntity.ok(ApiResponse.success("Official certificate generated successfully", certificate));
    }

    @GetMapping(value = "/paths/{id}/certificate/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> downloadCertificatePdf(@PathVariable Long id) {
        PathCertificateResponse certificate = certificationService.getCertificate(id);
        byte[] pdfBytes = certificatePdfService.generateCertificatePdf(certificate);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDisposition(ContentDisposition.inline()
                .filename("certificat_tradex_pro_" + id + ".pdf")
                .build());
        headers.setContentLength(pdfBytes.length);

        return new ResponseEntity<>(pdfBytes, headers, HttpStatus.OK);
    }

    @GetMapping("/certificates/verify/{code}")
    @PreAuthorize("permitAll()")
    public ResponseEntity<ApiResponse<CertificateVerificationResponse>> verifyCertificate(@PathVariable String code) {
        CertificateVerificationResponse verification = certificationService.verifyCertificate(code);
        String msg = verification.isValid()
                ? "Authentic, verified certificate"
                : "Invalid or unknown certificate";
        return ResponseEntity.ok(ApiResponse.success(msg, verification));
    }

    @PostMapping("/enrollments")
    public ResponseEntity<ApiResponse<EnrollmentResponse>> enroll(@Valid @RequestBody EnrollmentRequest request) {
        EnrollmentResponse response = pathService.enrollCurrentUSer(request);
        return new ResponseEntity<>(
                ApiResponse.success("Path enrolment confirmed successfully", response),
                HttpStatus.CREATED
        );
    }

    @GetMapping("/my-enrollments")
    public ResponseEntity<ApiResponse<List<EnrollmentResponse>>> getMyEnrollments() {
        List<EnrollmentResponse> enrollments = pathService.getMyEnrollments();
        return ResponseEntity.ok(ApiResponse.success("Your enrolments retrieved successfully", enrollments));
    }

    @GetMapping("/courses/{id}")
    public ResponseEntity<ApiResponse<CourseDetailResponse>> getCourseById(@PathVariable Long id) {
        CourseDetailResponse course = pathService.getCourseById(id);
        return ResponseEntity.ok(ApiResponse.success("Course details retrieved successfully", course));
    }

    @GetMapping("/paths/{pathId}/courses")
    public ResponseEntity<ApiResponse<List<CourseSummaryResponse>>> getCoursesByPath(@PathVariable Long pathId) {
        List<CourseSummaryResponse> courses = pathService.getCoursesByPath(pathId);
        return ResponseEntity.ok(ApiResponse.success("Path courses retrieved successfully", courses));
    }

    @GetMapping("/lessons/{id}")
    public ResponseEntity<ApiResponse<LessonResponse>> getLessonById(@PathVariable Long id) {
        LessonResponse lesson = lessonService.getLessonById(id);
        return ResponseEntity.ok(ApiResponse.success("Lesson content retrieved successfully", lesson));
    }

    @PostMapping("/lessons/{id}/complete")
    public ResponseEntity<ApiResponse<LessonResponse>> completeLesson(@PathVariable Long id) {
        LessonResponse lesson = lessonService.completeLesson(id);
        return ResponseEntity.ok(ApiResponse.success("Lesson completed successfully. Your progress has been updated.", lesson));
    }
}

