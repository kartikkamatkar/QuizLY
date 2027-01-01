import { useState, useEffect, useRef, useCallback } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { motion } from 'framer-motion';
import { FiClock, FiCheckSquare, FiAlertCircle, FiArrowLeft, FiArrowRight } from 'react-icons/fi';
import { submitQuizAnswers as submitQuizRequest } from '../services/quizService';
import { getErrorMessage } from '../utils/errorUtils';
import { safeParseUser } from '../utils/storageUtils';
import { formatMinutesSeconds } from '../utils/formatUtils';
import { DEFAULT_QUIZ_TIME_LIMIT_MINUTES } from '../config/env';

const QuizTaking = () => {
  const location = useLocation();
  const navigate = useNavigate();
  const session = location.state?.quizSession;

  const quizId = session?.quizId;
  const title = session?.title || 'Quiz';
  const questions = session?.questions || [];
  const timeLimitMinutes = session?.timeLimit > 0 ? session.timeLimit : DEFAULT_QUIZ_TIME_LIMIT_MINUTES;

  const [currentIdx, setCurrentIdx] = useState(0);
  const [answers, setAnswers] = useState({});
  const [timeRemaining, setTimeRemaining] = useState(timeLimitMinutes * 60);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');

  const answersRef = useRef({});
  const hasSubmittedRef = useRef(false);

  useEffect(() => {
    answersRef.current = answers;
  }, [answers]);

  // Redirect if accessed directly without an active quiz session
  useEffect(() => {
    if (!session) {
      navigate('/quizzes', { replace: true });
    }
  }, [session, navigate]);

  const submitQuizAnswers = useCallback(async () => {
    if (!session || hasSubmittedRef.current) return;
    hasSubmittedRef.current = true;
    setSubmitting(true);
    setError('');

    try {
      const user = safeParseUser();
      if (!user) {
        hasSubmittedRef.current = false;
        setError('User session expired. Please sign in again.');
        setSubmitting(false);
        return;
      }

      const response = await submitQuizRequest({
        userId: user.id,
        quizId,
        answers: answersRef.current,
      });

      navigate('/result/summary', {
        state: {
          resultData: response.data,
          quizTitle: title,
        },
      });
    } catch (err) {
      console.error('Error submitting quiz answers:', err);
      hasSubmittedRef.current = false;
      setError(getErrorMessage(err, 'An error occurred while submitting your answers. Please try again.'));
      setSubmitting(false);
    }
  }, [session, quizId, title, navigate]);

  // Countdown timer (pure updater, no side effects inside setState)
  useEffect(() => {
    if (!session || questions.length === 0) return;

    const timer = setInterval(() => {
      setTimeRemaining((prev) => {
        if (prev <= 1) {
          clearInterval(timer);
          return 0;
        }
        return prev - 1;
      });
    }, 1000);

    return () => clearInterval(timer);
  }, [session, questions.length]);

  // Auto-submit once countdown reaches zero
  useEffect(() => {
    if (session && questions.length > 0 && timeRemaining === 0 && !hasSubmittedRef.current) {
      submitQuizAnswers();
    }
  }, [session, questions.length, timeRemaining, submitQuizAnswers]);

  if (!session) return null;

  if (questions.length === 0) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-black px-6 text-center">
        <div className="max-w-md space-y-6">
          <FiAlertCircle className="mx-auto text-mono-gray-400" size={48} />
          <h2 className="text-2xl font-display font-bold text-white uppercase">No Questions Available</h2>
          <p className="text-mono-gray-400 text-sm">This quiz currently has no questions configured.</p>
          <button onClick={() => navigate('/quizzes')} className="mono-btn-primary mx-auto">
            Back to Quizzes
          </button>
        </div>
      </div>
    );
  }

  const formatTime = formatMinutesSeconds;

  const handleSelectOption = (questionId, optionValue) => {
    setAnswers((prev) => ({
      ...prev,
      [questionId]: optionValue,
    }));
  };

  const handleNext = () => {
    if (currentIdx < questions.length - 1) {
      setCurrentIdx((idx) => idx + 1);
    }
  };

  const handlePrev = () => {
    if (currentIdx > 0) {
      setCurrentIdx((idx) => idx - 1);
    }
  };

  const handleFormSubmit = (e) => {
    e.preventDefault();
    const unansweredCount = questions.length - Object.keys(answers).length;
    const message =
      unansweredCount > 0
        ? `You have left ${unansweredCount} question(s) unanswered. Are you sure you want to submit?`
        : 'Are you sure you want to submit this quiz?';
    if (!window.confirm(message)) return;
    submitQuizAnswers();
  };

  const activeQuestion = questions[currentIdx];
  const isQuestionAnswered = (id) => Boolean(answers[id]);

  return (
    <div className="min-h-screen pt-28 pb-20 px-6 sm:px-8 bg-black flex flex-col justify-between">
      {/* Header Panel */}
      <div className="max-w-6xl w-full mx-auto bg-mono-gray-900 border border-mono-gray-800 p-6 rounded-2xl flex flex-col sm:flex-row items-start sm:items-center justify-between gap-4 mb-10">
        <div className="space-y-1.5">
          <span className="text-[10px] font-bold text-mono-gray-400 font-mono uppercase tracking-wider block">
            QUIZ TAKING IN PROGRESS
          </span>
          <h2 className="text-xl font-display font-bold text-white uppercase line-clamp-1">
            {title}
          </h2>
        </div>

        {/* Timer Box */}
        <div className="flex items-center gap-2.5 px-5 py-2.5 border border-mono-gray-800 bg-black rounded-xl text-white font-mono font-bold text-base shrink-0">
          <FiClock className={timeRemaining < 60 ? 'text-white animate-pulse' : 'text-mono-gray-400'} size={18} />
          <span className={timeRemaining < 60 ? 'text-white font-extrabold' : ''}>
            {formatTime(timeRemaining)}
          </span>
        </div>
      </div>

      {/* Main Grid Workspace */}
      <div className="max-w-6xl w-full mx-auto grid md:grid-cols-4 gap-8 items-start flex-1 mb-10">
        {/* LEFT PANEL: Quick Navigation Matrix */}
        <div className="bg-mono-gray-900 border border-mono-gray-800 p-6 rounded-2xl space-y-5 md:col-span-1">
          <h3 className="text-xs font-bold text-mono-gray-400 font-mono uppercase tracking-wider">
            Navigation Grid
          </h3>

          <div className="grid grid-cols-5 gap-2.5">
            {questions.map((q, idx) => {
              const answered = isQuestionAnswered(q.id);
              const active = idx === currentIdx;

              return (
                <button
                  key={q.id}
                  onClick={() => setCurrentIdx(idx)}
                  className={`w-10 h-10 rounded-lg text-sm font-mono font-bold transition-all duration-200 cursor-pointer ${
                    active
                      ? 'bg-black text-white border-2 border-white'
                      : answered
                        ? 'bg-white text-black font-extrabold'
                        : 'bg-black text-mono-gray-400 border border-mono-gray-800 hover:border-mono-gray-600'
                  }`}
                >
                  {idx + 1}
                </button>
              );
            })}
          </div>

          <div className="border-t border-mono-gray-800/80 pt-5 space-y-2.5 text-xs font-mono text-mono-gray-400">
            <div className="flex items-center gap-2.5">
              <span className="w-3 h-3 rounded bg-white" />
              <span>Answered</span>
            </div>
            <div className="flex items-center gap-2.5">
              <span className="w-3 h-3 rounded bg-black border-2 border-white" />
              <span>Current Question</span>
            </div>
            <div className="flex items-center gap-2.5">
              <span className="w-3 h-3 rounded bg-black border border-mono-gray-800" />
              <span>Unattempted</span>
            </div>
          </div>
        </div>

        {/* RIGHT PANEL: Question content card */}
        <div className="md:col-span-3 space-y-6">
          {error && (
            <div className="p-4 bg-black border-l-4 border-white/40 border border-mono-gray-800 text-white rounded-xl flex items-center gap-3 text-sm">
              <FiAlertCircle className="text-white shrink-0" size={18} />
              <span className="flex-1">{error}</span>
            </div>
          )}

          {activeQuestion && (
            <motion.div
              key={activeQuestion.id}
              initial={{ opacity: 0, x: 10 }}
              animate={{ opacity: 1, x: 0 }}
              exit={{ opacity: 0, x: -10 }}
              transition={{ duration: 0.2 }}
              className="bg-mono-gray-900 border border-mono-gray-800 rounded-3xl p-6 sm:p-8 lg:p-10 space-y-7"
            >
              <div className="flex flex-wrap justify-between items-center gap-3 border-b border-mono-gray-800/80 pb-5">
                <span className="text-[11px] font-bold text-mono-gray-400 font-mono tracking-wider uppercase">
                  QUESTION {currentIdx + 1} OF {questions.length}
                </span>
                {activeQuestion.topic && (
                  <span className="text-[10px] text-white border border-mono-gray-700 px-2.5 py-1 rounded font-mono uppercase">
                    {activeQuestion.topic}
                  </span>
                )}
              </div>

              <h2 className="text-xl sm:text-2xl lg:text-3xl font-display font-semibold text-white leading-relaxed">
                {activeQuestion.question}
              </h2>

              <div className="space-y-4 pt-2">
                {[
                  { key: 'optionA', val: activeQuestion.optionA, letter: 'A' },
                  { key: 'optionB', val: activeQuestion.optionB, letter: 'B' },
                  { key: 'optionC', val: activeQuestion.optionC, letter: 'C' },
                  { key: 'optionD', val: activeQuestion.optionD, letter: 'D' },
                ].map((opt) => {
                  const isSelected = answers[activeQuestion.id] === opt.key;

                  return (
                    <button
                      key={opt.key}
                      onClick={() => handleSelectOption(activeQuestion.id, opt.key)}
                      className={`w-full text-left p-4 lg:p-5 rounded-xl border text-sm lg:text-base transition-all duration-200 flex items-center gap-4 cursor-pointer group ${
                        isSelected
                          ? 'bg-white text-black border-white font-semibold shadow-lg'
                          : 'bg-black text-mono-gray-300 border-mono-gray-800 hover:border-mono-gray-500 hover:text-white'
                      }`}
                    >
                      <span
                        className={`w-7 h-7 rounded border flex items-center justify-center text-sm font-mono font-bold shrink-0 transition-all duration-200 ${
                          isSelected
                            ? 'bg-black text-white border-black'
                            : 'border-mono-gray-700 text-mono-gray-400 group-hover:border-white group-hover:text-white'
                        }`}
                      >
                        {opt.letter}
                      </span>
                      <span className="leading-relaxed">{opt.val}</span>
                    </button>
                  );
                })}
              </div>
            </motion.div>
          )}

          {/* Nav Controls */}
          <div className="flex justify-between items-center gap-4 mt-4">
            <button
              onClick={handlePrev}
              disabled={currentIdx === 0}
              className="px-6 py-3.5 rounded-xl border border-mono-gray-800 hover:border-white text-mono-gray-400 hover:text-white disabled:opacity-30 disabled:cursor-not-allowed transition-all duration-200 cursor-pointer flex items-center gap-2 text-xs font-bold font-mono"
            >
              <FiArrowLeft size={15} /> PREV
            </button>

            {currentIdx < questions.length - 1 ? (
              <button
                onClick={handleNext}
                className="px-6 py-3.5 bg-white text-black border-2 border-white hover:bg-black hover:text-white rounded-xl transition-all duration-200 cursor-pointer flex items-center gap-2 text-xs font-bold font-mono group"
              >
                NEXT <FiArrowRight size={15} className="group-hover:translate-x-1 transition-transform duration-200" />
              </button>
            ) : (
              <button
                onClick={handleFormSubmit}
                disabled={submitting}
                className="px-7 py-3.5 bg-white text-black hover:bg-black hover:text-white border-2 border-white rounded-xl transition-all duration-200 cursor-pointer flex items-center gap-2 text-xs font-bold tracking-wider uppercase font-mono disabled:opacity-50 disabled:cursor-not-allowed group"
              >
                {submitting ? (
                  <div className="w-4 h-4 border-2 border-black border-t-transparent rounded-full animate-spin" />
                ) : (
                  <>
                    <FiCheckSquare size={15} className="group-hover:scale-110 transition-transform duration-200" /> SUBMIT QUIZ
                  </>
                )}
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
};

export default QuizTaking;
