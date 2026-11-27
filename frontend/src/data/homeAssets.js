import banner from '../../img/banners/imagination.webp'
import hotTopics from '../../img/news/hot-topics.webp'
import ai from '../../img/courses/artificial-intelligence.webp'
import programming from '../../img/courses/creative-programming.webp'
import robotics from '../../img/courses/robotics.webp'
import design from '../../img/courses/creative-design.webp'
import openClasses from '../../img/courses/open-classes.webp'
import debugging from '../../img/products/debugging.webp'
import concepts from '../../img/products/key-concepts.webp'
import walkthrough from '../../img/products/project-walkthrough.webp'
import optimization from '../../img/products/code-optimization.webp'
import growth from '../../img/competitions/growth-support.webp'
import services from '../../img/competitions/services.webp'
import talents from '../../img/competitions/talents.webp'
import planning from '../../img/competitions/planning.webp'
import exams from '../../img/competitions/exams.webp'
import policy from '../../img/teachers/policy-study.webp'
import teaching from '../../img/teachers/course-teaching.webp'
import research from '../../img/teachers/virtual-research.webp'
import certification from '../../img/teachers/teacher-certification.webp'
import engineering from '../../img/photography/engineering.jpg'
import university from '../../img/photography/university.jpg'
import laboratory from '../../img/photography/laboratory.jpg'
import seminar from '../../img/photography/seminar.jpg'

export { banner, hotTopics }
export const courseArtwork = [ai, programming, robotics, design, openClasses]
export const productResources = [
  {
    title: '代码报错排查',
    description: '带你看懂常见报错提示，学会定位 bug，告别代码一跑就红。',
    image: debugging,
    topic: 'debugging',
  },
  {
    title: '知识点理解难点',
    description: '循环、条件判断、变量等抽象知识点通俗拆解，理顺编程逻辑。',
    image: concepts,
    topic: 'key-concepts',
  },
  {
    title: '实操思路讲解',
    description: '拿到项目不知道怎么下手？跟着视频梳理思路，学会自主规划代码。',
    image: walkthrough,
    topic: 'project-walkthrough',
  },
  {
    title: '代码优化技巧',
    description: '学习精简代码、规范写法，写出简洁、可读性更强的程序。',
    image: optimization,
    topic: 'code-optimization',
  },
].map((item) => ({ ...item, to: { path: '/products/resources', query: { topic: item.topic } } }))

export const competitionArtwork = {
  '/competitions': growth,
  '/competitions/services': services,
  '/competitions/talents': talents,
  '/competitions/planning': planning,
  '/competitions/exams': exams,
}
export const teacherArtwork = {
  '/teacher-growth/policies': policy,
  '/teacher-growth/teaching': teaching,
  '/teacher-growth/research': research,
  '/teacher-growth/certificates': certification,
}
export const studyArtwork = {
  '/study-tours/enterprises': engineering,
  '/study-tours/universities': university,
  '/study-tours/institutes': laboratory,
  '/study-tours/experts': seminar,
}
