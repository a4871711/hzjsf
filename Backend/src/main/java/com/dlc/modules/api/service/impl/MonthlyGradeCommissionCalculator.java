package com.dlc.modules.api.service.impl;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/** 包月课程与等级分别计提；等级基数由明确的业务策略传入，不隐式猜测未达标政策。 */
public final class MonthlyGradeCommissionCalculator {
    public enum GradeBasis { ACTUAL_SHARE, STANDARD_LESSONS, NO_GRADE_BELOW_STANDARD }
    private static final BigDecimal HUNDRED=new BigDecimal("100");
    private MonthlyGradeCommissionCalculator() { }

    public static Result calculate(BigDecimal periodAmount,int lessons,int totalLessons,int standardLessons,
            BigDecimal courseRate,BigDecimal fixedFee,BigDecimal gradeRate,GradeBasis policy) {
        if(periodAmount==null || periodAmount.signum()<0 || lessons<0 || totalLessons<=0 || lessons>totalLessons
                || standardLessons<=0 || fixedFee==null || fixedFee.signum()<0 || policy==null
                || !PrivateSettlementRules.validRate(courseRate) || !PrivateSettlementRules.validRate(gradeRate))
            throw new IllegalArgumentException("包月课程、等级或基数配置不完整");
        BigDecimal share=periodAmount.multiply(BigDecimal.valueOf(lessons)).divide(BigDecimal.valueOf(totalLessons),12,RoundingMode.HALF_UP);
        boolean reached=totalLessons>=standardLessons;
        BigDecimal course=reached?share.multiply(courseRate).divide(HUNDRED):fixedFee.multiply(BigDecimal.valueOf(lessons));
        BigDecimal gradeBasis=!reached && policy==GradeBasis.STANDARD_LESSONS
                ?periodAmount.multiply(BigDecimal.valueOf(lessons)).divide(BigDecimal.valueOf(standardLessons),12,RoundingMode.HALF_UP):share;
        // 包月未达标不计等级奖励；保留等级比例快照，达标后仍按原规则计提。
        if (!reached && policy == GradeBasis.NO_GRADE_BELOW_STANDARD) {
            gradeBasis = BigDecimal.ZERO;
        }
        BigDecimal grade=gradeBasis.multiply(gradeRate).divide(HUNDRED);
        BigDecimal total=course.add(grade).setScale(2,RoundingMode.HALF_UP);
        BigDecimal courseAmount=course.setScale(2,RoundingMode.HALF_UP);
        return new Result(share,gradeBasis,reached?courseRate:null,gradeRate,course,grade,courseAmount,total.subtract(courseAmount));
    }

    /** 同一教练跨店先合计再分配，最后门店吸收分项尾差，避免拆成多行后重复舍入。 */
    public static List<Result> allocateForCoach(List<Result> rows) {
        BigDecimal rawCourse=BigDecimal.ZERO,rawGrade=BigDecimal.ZERO;
        for(Result row:rows){rawCourse=rawCourse.add(row.rawCourse);rawGrade=rawGrade.add(row.rawGrade);}
        BigDecimal courseTarget=rawCourse.setScale(2,RoundingMode.HALF_UP);
        BigDecimal gradeTarget=rawCourse.add(rawGrade).setScale(2,RoundingMode.HALF_UP).subtract(courseTarget);
        BigDecimal assignedCourse=BigDecimal.ZERO,assignedGrade=BigDecimal.ZERO;
        List<Result> result=new ArrayList<>();
        for(int i=0;i<rows.size();i++) {
            Result row=rows.get(i); boolean last=i==rows.size()-1;
            BigDecimal course=last?courseTarget.subtract(assignedCourse):row.rawCourse.setScale(2,RoundingMode.DOWN);
            BigDecimal grade=last?gradeTarget.subtract(assignedGrade):row.rawGrade.setScale(2,RoundingMode.DOWN);
            assignedCourse=assignedCourse.add(course);assignedGrade=assignedGrade.add(grade);
            result.add(new Result(row.basis,row.gradeBasis,row.courseRate,row.gradeRate,row.rawCourse,row.rawGrade,course,grade));
        }
        return result;
    }

    public static final class Result {
        private final BigDecimal basis,gradeBasis,courseRate,gradeRate,rawCourse,rawGrade,courseAmount,gradeAmount;
        private Result(BigDecimal basis,BigDecimal gradeBasis,BigDecimal courseRate,BigDecimal gradeRate,
                BigDecimal rawCourse,BigDecimal rawGrade,BigDecimal courseAmount,BigDecimal gradeAmount) {
            this.basis=basis;this.gradeBasis=gradeBasis;this.courseRate=courseRate;this.gradeRate=gradeRate;
            this.rawCourse=rawCourse;this.rawGrade=rawGrade;this.courseAmount=courseAmount;this.gradeAmount=gradeAmount;
        }
        public BigDecimal getBasis(){return basis;}
        public BigDecimal getGradeBasis(){return gradeBasis;}
        public BigDecimal getCourseRate(){return courseRate;}
        public BigDecimal getGradeRate(){return gradeRate;}
        public BigDecimal getCourseAmount(){return courseAmount;}
        public BigDecimal getGradeAmount(){return gradeAmount;}
        public BigDecimal getTotal(){return courseAmount.add(gradeAmount);}
    }
}
