package com.dlc.modules.api.service.impl;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.dlc.modules.api.service.impl.MonthlyGradeCommissionCalculator.GradeBasis.*;

public class MonthlyGradeCommissionCalculatorTest {
    @Test public void reachedStandardAddsCourseAndGradeInsteadOfMultiplyingPercentages() {
        MonthlyGradeCommissionCalculator.Result r=calculate("1000",2,2,2,ACTUAL_SHARE);
        money("400",r.getCourseAmount());money("10",r.getGradeAmount());money("410",r.getTotal());
    }
    @Test public void belowStandardKeepsFixedCourseFeeAndSeparatelyComputesActualShareGrade() {
        MonthlyGradeCommissionCalculator.Result r=calculate("1000",2,2,10,ACTUAL_SHARE);
        money("100",r.getCourseAmount());money("10",r.getGradeAmount());money("110",r.getTotal());assertNull(r.getCourseRate());
    }
    @Test public void belowStandardCanExplicitlyUseStandardLessonBasisForGrade() {
        MonthlyGradeCommissionCalculator.Result r=calculate("1000",2,2,10,STANDARD_LESSONS);
        money("100",r.getCourseAmount());money("2",r.getGradeAmount());money("102",r.getTotal());
    }
    @Test public void multipleCoachesArePaidOnlyTheirOwnLessonShare() {
        money("246",calculate("1000",6,10,10,ACTUAL_SHARE).getTotal());
        money("164",calculate("1000",4,10,10,ACTUAL_SHARE).getTotal());
    }
    @Test public void splittingAcrossStoresDoesNotChangeTheCoachTotal() {
        MonthlyGradeCommissionCalculator.Result row=calculate("0.10",1,3,3,ACTUAL_SHARE);
        List<MonthlyGradeCommissionCalculator.Result> rows=MonthlyGradeCommissionCalculator.allocateForCoach(Arrays.asList(row,row,row));
        BigDecimal sum=BigDecimal.ZERO;
        for(MonthlyGradeCommissionCalculator.Result r:rows){assertTrue(r.getCourseAmount().signum()>=0);assertTrue(r.getGradeAmount().signum()>=0);sum=sum.add(r.getTotal());}
        money("0.04",sum);money("0.04",calculate("0.10",3,3,3,ACTUAL_SHARE).getTotal());
    }
    @Test(expected=IllegalArgumentException.class) public void missingPolicyIsNotSilentlyGuessed() {
        calculate("1000",1,1,10,null);
    }
    @Test public void belowStandardHasNoGradeButBoundaryStillPaysGrade() {
        MonthlyGradeCommissionCalculator.Result below=calculate("1000",9,9,10,NO_GRADE_BELOW_STANDARD);
        money("450",below.getTotal());money("0",below.getGradeAmount());money("0",below.getGradeBasis());
        money("410",calculate("1000",10,10,10,NO_GRADE_BELOW_STANDARD).getTotal());
    }
    private MonthlyGradeCommissionCalculator.Result calculate(String paid,int n,int all,int standard,MonthlyGradeCommissionCalculator.GradeBasis policy){
        return MonthlyGradeCommissionCalculator.calculate(new BigDecimal(paid),n,all,standard,new BigDecimal("40"),new BigDecimal("50"),new BigDecimal("1"),policy);
    }
    private void money(String expected,BigDecimal value){assertEquals(0,new BigDecimal(expected).compareTo(value));}
}
