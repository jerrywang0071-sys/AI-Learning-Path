# 测验和追加练习

## 项目任务验收

项目模式中，选择题只用于练习。学习者按节点标准提交成果，后端核对评阅凭据、每条标准和前置依赖，再更新进度。课程模式可通过首批测验或开放任务完成节点。

首次通过测验后可以继续练习。后续批次用于练习和统计，不会重复完成学习节点。

## 前端流程

1. 打开测验时，`App.jsx` 调用 `fetchIssuedQuestions()` 获取已出题摘要。
2. `QuizModal.jsx` 根据批次区分首次测验和追加练习。首次测验按答题结果调用通过或未通过的回调，追加批次调用 `onPracticeComplete`。
3. 用户继续练习时，`handleRequestMoreQuiz` 传入批次号、排除的题目 ID、题目指纹和已确认的学习范围。获取新题后刷新已出题摘要。

## 后端流程

- `GET /api/quizzes/issued` 返回当前用户已出题目的摘要。
- `QuizQuestionRegistry` 根据已登记的题目和本次排除项检查重复，成功生成后登记新题。
- `AiGatewayService` 与 `AiPromptFactory` 负责题目生成和校验。前端的本地去重逻辑位于 `src/utils/quiz.js`。
