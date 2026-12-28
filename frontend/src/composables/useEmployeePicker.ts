import { ref } from 'vue'
import { listEmployees, type EmployeeVO } from '@/api/archive'

/** 员工下拉选择器的公共状态与搜索逻辑。 */
export function useEmployeePicker() {
  const employeeLoading = ref(false)
  const employees = ref<EmployeeVO[]>([])

  async function searchEmployees(kw: string) {
    employeeLoading.value = true
    try {
      const res = await listEmployees({ keyword: kw || undefined, pageNo: 1, pageSize: 20 })
      employees.value = res.records
    } finally {
      employeeLoading.value = false
    }
  }

  return { employees, employeeLoading, searchEmployees }
}
