import { Injectable } from '@angular/core';
import { HttpClient, HttpParams } from '@angular/common/http';
import { Observable, throwError } from 'rxjs';
import { catchError } from 'rxjs/operators';
import { environment } from '../../../environments/environment';
import {
  ApiResponse,
  LearningPath,
  CourseSummary,
  CourseDetail,
  LessonDetail,
  ResumeResponse,
  MistakeQuestionItem,
  StartQuizResponse,
  SubmitQuizAnswer,
  QuizResultResponse,
  MarketScenario,
  StartScenarioResponse,
  ScenarioStepResponse,
  ScenarioDecisionResult,
  ScenarioCompletionResponse,
  SkillMasteryItem,
  RecommendationItem,
  CertificateResponse,
  LeaderboardUser,
  WeeklyChallenge,
  UserChallengeStatus,
  UserChallengeSummary,
  ChallengeDuelComparison,
  ChallengeLeaderboardEntry,
  AdminLearningStats,
  AdminPathDetailStats,
  AdminCandidateSummary,
  AdminCandidateDetail,
  AdminChallengeOverview,
  AdminChallengeParticipation,
  PracticalExerciseResult,
  PracticalExerciseStatus
} from '../models/learning.model';

@Injectable({
  providedIn: 'root'
})
export class LearningService {
  private readonly baseUrl = `${environment.apiUrl}/learning`;
  private readonly adminUrl = `${environment.apiUrl}/admin/learning`;

  constructor(private http: HttpClient) {}

  // ==========================================
  // 1. ESPACE ÉTUDIANT : CURSUS, LEÇONS & REPRISE
  // ==========================================
  getResume(): Observable<ApiResponse<ResumeResponse>> {
    return this.http.get<ApiResponse<ResumeResponse>>(`${this.baseUrl}/me/resume`);
  }

  getPaths(): Observable<ApiResponse<LearningPath[]>> {
    return this.http.get<ApiResponse<LearningPath[]>>(`${this.baseUrl}/paths`);
  }

  getPathById(id: number): Observable<ApiResponse<LearningPath>> {
    return this.http.get<ApiResponse<LearningPath>>(`${this.baseUrl}/paths/${id}`);
  }

  getCoursesByPath(pathId: number): Observable<ApiResponse<CourseSummary[]>> {
    return this.http.get<ApiResponse<CourseSummary[]>>(`${this.baseUrl}/paths/${pathId}/courses`);
  }

  enrollPath(id: number): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.baseUrl}/enrollments`, { pathId: id });
  }

  getCourseDetail(id: number): Observable<ApiResponse<CourseDetail>> {
    return this.http.get<ApiResponse<CourseDetail>>(`${this.baseUrl}/courses/${id}`);
  }

  getLessonDetail(id: number): Observable<ApiResponse<LessonDetail>> {
    return this.http.get<ApiResponse<LessonDetail>>(`${this.baseUrl}/lessons/${id}`);
  }

  completeLesson(id: number): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.baseUrl}/lessons/${id}/complete`, {});
  }

  // ==========================================
  // 2. QUIZ & ÉVALUATIONS ANTI-TRICHE
  // ==========================================
  startQuiz(quizId: number): Observable<ApiResponse<StartQuizResponse>> {
    return this.http.post<ApiResponse<StartQuizResponse>>(`${this.baseUrl}/quizzes/${quizId}/start`, {});
  }

  submitQuiz(attemptId: number, answers: SubmitQuizAnswer[]): Observable<ApiResponse<QuizResultResponse>> {
    return this.http.post<ApiResponse<QuizResultResponse>>(`${this.baseUrl}/attempts/${attemptId}/submit`, { answers });
  }

  getQuizAttemptResult(attemptId: number): Observable<ApiResponse<QuizResultResponse>> {
    return this.http.get<ApiResponse<QuizResultResponse>>(`${this.baseUrl}/attempts/${attemptId}/result`);
  }

  getMistakes(page = 0, size = 20): Observable<ApiResponse<any>> {
    return this.http.get<ApiResponse<any>>(`${this.baseUrl}/me/mistakes?page=${page}&size=${size}`);
  }

  getMyQuizHistory(): Observable<ApiResponse<any[]>> {
    return this.http.get<ApiResponse<any[]>>(`${this.baseUrl}/my-quiz-history`);
  }

  // ==========================================
  // 3. SIMULATEUR SALLE DE MARCHÉ & EXERCICES
  // ==========================================
  getScenarios(): Observable<ApiResponse<MarketScenario[]>> {
    return this.http.get<ApiResponse<MarketScenario[]>>(`${this.baseUrl}/scenarios`);
  }

  getExercises(): Observable<ApiResponse<MarketScenario[]>> {
    return this.http.get<ApiResponse<MarketScenario[]>>(`${this.baseUrl}/exercises`);
  }

  startExercise(id: string): Observable<ApiResponse<StartScenarioResponse>> {
    return this.http.post<ApiResponse<StartScenarioResponse>>(`${this.baseUrl}/exercises/${id}/start`, {});
  }

  getSimulationHistory(): Observable<ApiResponse<any>> {
    return this.http.get<ApiResponse<any>>(`${this.baseUrl}/my-simulation-history`);
  }

  startScenario(scenarioCode: string): Observable<ApiResponse<StartScenarioResponse>> {
    return this.http.post<ApiResponse<StartScenarioResponse>>(`${this.baseUrl}/scenarios/${scenarioCode}/start`, {});
  }

  getCurrentStep(sessionId: number): Observable<ApiResponse<ScenarioStepResponse>> {
    return this.http.get<ApiResponse<ScenarioStepResponse>>(`${this.baseUrl}/sessions/${sessionId}/current-step`);
  }

  submitDecision(sessionId: number, choiceId: string): Observable<ApiResponse<ScenarioDecisionResult>> {
    return this.http.post<ApiResponse<ScenarioDecisionResult>>(`${this.baseUrl}/sessions/${sessionId}/decisions`, { choiceId });
  }

  completeScenario(sessionId: number): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.baseUrl}/sessions/${sessionId}/finish`, {});
  }

  abandonScenario(sessionId: number): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.baseUrl}/sessions/${sessionId}/abandon`, {});
  }

  // ==========================================
  // 4. RADAR, RECOMMANDATIONS, CERTIFICAT, DÉFIS & PROGRESSION
  // ==========================================
  getMyProgress(): Observable<ApiResponse<any>> {
    return this.http.get<ApiResponse<any>>(`${this.baseUrl}/me/progress`);
  }

  submitPracticalExercise(code: string, answer: number): Observable<ApiResponse<PracticalExerciseResult>> {
    return this.http.post<ApiResponse<PracticalExerciseResult>>(`${this.baseUrl}/practical-exercises/${encodeURIComponent(code)}/submit`, { answer });
  }

  getPracticalExerciseProgress(): Observable<ApiResponse<PracticalExerciseStatus[]>> {
    return this.http.get<ApiResponse<PracticalExerciseStatus[]>>(`${this.baseUrl}/practical-exercises/me`);
  }

  getMyBadges(): Observable<ApiResponse<string[]>> {
    return this.http.get<ApiResponse<string[]>>(`${this.baseUrl}/me/badges`);
  }

  getSkillsMastery(): Observable<ApiResponse<SkillMasteryItem[]>> {
    return this.http.get<ApiResponse<SkillMasteryItem[]>>(`${this.baseUrl}/me/skills`);
  }

  getRecommendations(): Observable<ApiResponse<RecommendationItem[]>> {
    return this.http.get<ApiResponse<RecommendationItem[]>>(`${this.baseUrl}/me/recommendations`);
  }

  getCertificate(pathId: number): Observable<ApiResponse<CertificateResponse>> {
    return this.http.get<ApiResponse<CertificateResponse>>(`${this.baseUrl}/paths/${pathId}/certificate`);
  }

  downloadCertificatePdf(pathId: number): Observable<Blob> {
    return this.http.get(`${this.baseUrl}/paths/${pathId}/certificate/pdf`, { responseType: 'blob' });
  }

  verifyCertificate(code: string): Observable<ApiResponse<CertificateResponse>> {
    return this.http.get<ApiResponse<CertificateResponse>>(`${this.baseUrl}/certificates/verify/${code}`);
  }

  getLeaderboard(): Observable<ApiResponse<LeaderboardUser[]>> {
    return this.http.get<ApiResponse<LeaderboardUser[]>>(`${this.baseUrl}/leaderboard`);
  }

  getChallenges(): Observable<ApiResponse<WeeklyChallenge[]>> {
    return this.http.get<ApiResponse<WeeklyChallenge[]>>(`${this.baseUrl}/challenges`);
  }

  getMyChallenges(): Observable<ApiResponse<UserChallengeStatus[]>> {
    return this.http.get<ApiResponse<UserChallengeStatus[]>>(`${this.baseUrl}/challenges/me`);
  }

  getChallengeSummary(): Observable<ApiResponse<UserChallengeSummary>> {
    return this.http.get<ApiResponse<UserChallengeSummary>>(`${this.baseUrl}/challenges/summary`);
  }

  getChallengeDuel(code: string): Observable<ApiResponse<ChallengeDuelComparison>> {
    return this.http.get<ApiResponse<ChallengeDuelComparison>>(`${this.baseUrl}/challenges/${code}/duel`);
  }

  getChallengeLeaderboard(code: string): Observable<ApiResponse<ChallengeLeaderboardEntry[]>> {
    return this.http.get<ApiResponse<ChallengeLeaderboardEntry[]>>(`${this.baseUrl}/challenges/${code}/leaderboard`);
  }

  // ==========================================
  // 5. BACK-OFFICE ADMIN
  // ==========================================
  getAdminStats(): Observable<ApiResponse<AdminLearningStats>> {
    return this.http.get<ApiResponse<AdminLearningStats>>(`${this.adminUrl}/stats`);
  }

  getAdminPathDetailStats(pathId: number): Observable<ApiResponse<AdminPathDetailStats>> {
    return this.http.get<ApiResponse<AdminPathDetailStats>>(`${this.adminUrl}/stats/paths/${pathId}`);
  }

  getAdminPaths(): Observable<ApiResponse<LearningPath[]>> {
    return this.http.get<ApiResponse<LearningPath[]>>(`${this.adminUrl}/paths`);
  }

  getAdminPathCourses(pathId: number): Observable<ApiResponse<CourseSummary[]>> {
    return this.http.get<ApiResponse<CourseSummary[]>>(`${this.adminUrl}/paths/${pathId}/courses`);
  }

  getAdminCourseLessons(courseId: number): Observable<ApiResponse<LessonDetail[]>> {
    return this.http.get<ApiResponse<LessonDetail[]>>(`${this.adminUrl}/courses/${courseId}/lessons`);
  }

  getAdminCourseQuiz(courseId: number): Observable<ApiResponse<any>> {
    return this.http.get<ApiResponse<any>>(`${this.adminUrl}/courses/${courseId}/quiz`);
  }

  publishPath(pathId: number): Observable<ApiResponse<any>> {
    return this.http.patch<ApiResponse<any>>(`${this.adminUrl}/paths/${pathId}/publish`, {});
  }

  unpublishPath(pathId: number): Observable<ApiResponse<any>> {
    return this.http.patch<ApiResponse<any>>(`${this.adminUrl}/paths/${pathId}/unpublish`, {});
  }

  archivePath(pathId: number): Observable<ApiResponse<any>> {
    return this.http.patch<ApiResponse<any>>(`${this.adminUrl}/paths/${pathId}/archive`, {});
  }

  createAdminPath(payload: { title: string; description: string; level: string }): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.adminUrl}/paths`, payload);
  }

  updateAdminPath(pathId: number, payload: { title: string; description: string; level: string }): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/paths/${pathId}`, payload);
  }

  deleteAdminPath(pathId: number): Observable<ApiResponse<any>> {
    return this.http.delete<ApiResponse<any>>(`${this.adminUrl}/paths/${pathId}`);
  }

  publishCourse(courseId: number): Observable<ApiResponse<any>> {
    return this.http.patch<ApiResponse<any>>(`${this.adminUrl}/courses/${courseId}/publish`, {});
  }

  unpublishCourse(courseId: number): Observable<ApiResponse<any>> {
    return this.http.patch<ApiResponse<any>>(`${this.adminUrl}/courses/${courseId}/unpublish`, {});
  }

  archiveCourse(courseId: number): Observable<ApiResponse<any>> {
    return this.http.patch<ApiResponse<any>>(`${this.adminUrl}/courses/${courseId}/archive`, {});
  }

  createAdminCourse(payload: { code?: string; title: string; description: string; difficulty: string; duration: number; position: number; skillCategory: string; pathId: number }): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.adminUrl}/courses`, payload);
  }

  updateAdminCourse(courseId: number, payload: { code?: string; title: string; description: string; difficulty: string; duration: number; position: number; skillCategory: string; pathId: number }): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/courses/${courseId}`, payload);
  }

  reorderAdminCourses(pathId: number, orderedIds: number[]): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/paths/${pathId}/courses/reorder`, { orderedIds });
  }

  deleteAdminCourse(courseId: number): Observable<ApiResponse<any>> {
    return this.http.delete<ApiResponse<any>>(`${this.adminUrl}/courses/${courseId}`);
  }

  createAdminLesson(payload: { title: string; content: string; videoUrl?: string; resourceUrl?: string; position: number; courseId: number }): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.adminUrl}/lessons`, payload);
  }

  updateAdminLesson(lessonId: number, payload: { title: string; content: string; videoUrl?: string; resourceUrl?: string; position: number; courseId: number }): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/lessons/${lessonId}`, payload);
  }

  reorderAdminLessons(courseId: number, orderedIds: number[]): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/courses/${courseId}/lessons/reorder`, { orderedIds });
  }

  deleteAdminLesson(lessonId: number): Observable<ApiResponse<any>> {
    return this.http.delete<ApiResponse<any>>(`${this.adminUrl}/lessons/${lessonId}`);
  }

  createAdminQuiz(payload: { title: string; duration: number; passingScore: number; courseId: number }): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.adminUrl}/quizzes`, payload);
  }

  updateAdminQuiz(quizId: number, payload: { title: string; duration: number; passingScore: number; courseId: number }): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/quizzes/${quizId}`, payload);
  }

  deleteAdminQuiz(quizId: number): Observable<ApiResponse<any>> {
    return this.http.delete<ApiResponse<any>>(`${this.adminUrl}/quizzes/${quizId}`);
  }

  createAdminQuestion(payload: any): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.adminUrl}/questions`, payload);
  }

  updateAdminQuestion(questionId: number, payload: any): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/questions/${questionId}`, payload);
  }

  reorderAdminQuestions(quizId: number, orderedIds: number[]): Observable<ApiResponse<any>> {
    return this.http.put<ApiResponse<any>>(`${this.adminUrl}/quizzes/${quizId}/questions/reorder`, { orderedIds });
  }

  deleteAdminQuestion(questionId: number): Observable<ApiResponse<any>> {
    return this.http.delete<ApiResponse<any>>(`${this.adminUrl}/questions/${questionId}`);
  }

  getAdminCandidates(search?: string, enabled?: boolean | null): Observable<ApiResponse<AdminCandidateSummary[]>> {
    let params = new HttpParams();
    if (search && search.trim()) {
      params = params.set('search', search.trim());
    }
    if (enabled !== undefined && enabled !== null) {
      params = params.set('enabled', String(enabled));
    }
    return this.http.get<ApiResponse<AdminCandidateSummary[]>>(`${this.adminUrl}/candidates`, { params });
  }

  getAdminCandidateDetail(userId: number): Observable<ApiResponse<AdminCandidateDetail>> {
    return this.http.get<ApiResponse<AdminCandidateDetail>>(`${this.adminUrl}/candidates/${userId}`);
  }

  getAdminChallenges(): Observable<ApiResponse<AdminChallengeOverview[]>> {
    return this.http.get<ApiResponse<AdminChallengeOverview[]>>(`${this.adminUrl}/challenges`);
  }

  getAdminChallengeParticipations(code: string): Observable<ApiResponse<AdminChallengeParticipation[]>> {
    return this.http.get<ApiResponse<AdminChallengeParticipation[]>>(`${this.adminUrl}/challenges/${code}/participations`);
  }

  updateAdminChallengeConfig(code: string, payload: any): Observable<ApiResponse<AdminChallengeOverview>> {
    return this.http.put<ApiResponse<AdminChallengeOverview>>(`${this.adminUrl}/challenges/${code}`, payload);
  }

  // ==========================================
  // 12. MENTOR CHATBOT IA ADAPTATIF
  // ==========================================
  sendMentorMessage(
    message: string,
    context?: {
      history?: { sender: string; text: string }[];
      activeTab?: string;
      currentTopic?: string;
      currentAsset?: string;
      currentPrice?: number;
    }
  ): Observable<ApiResponse<any>> {
    return this.http.post<ApiResponse<any>>(`${this.baseUrl}/me/mentor-chat`, {
      message,
      history: context?.history || [],
      activeTab: context?.activeTab,
      currentTopic: context?.currentTopic,
      currentAsset: context?.currentAsset,
      currentPrice: context?.currentPrice
    }).pipe(
      catchError(err => {
        if (err?.status === 400) {
          return this.http.post<ApiResponse<any>>(`${this.baseUrl}/me/mentor-chat`, { message });
        }
        return throwError(() => err);
      })
    );
  }
}

