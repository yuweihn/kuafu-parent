<template>
<el-dialog title="设置Nginx执行文件" v-model="formVisible" width="500px" :close-on-click-modal="true" append-to-body draggable>
    <el-form :model="form" label-width="120px" :rules="formRules" ref="formRef">
        <el-form-item label="Nginx执行文件" prop="nginxExe">
            <el-input v-model="form.nginxExe" clearable autocomplete="off" style="width: 100%;" />
        </el-form-item>
    </el-form>
    <div slot="footer" class="dialog-footer">
        <el-button @click.native="formVisible = false">取消</el-button>
        <el-button type="primary" @click.native="editSubmit" :loading="loading" v-if="hasPerm(['conf.setting.nginxexe'])">提交</el-button>
    </div>
</el-dialog>
</template>

<script setup>
const {proxy} = getCurrentInstance();
const formVisible = ref(false);
const loading = ref(false);
const formRules = {
    nginxExe: [
        {required: true, message: '请输入Nginx执行文件', trigger: 'blur'}
    ]
};
const form = ref({
    nginxExe: null
});
const emit = defineEmits(["callback"]);


function show(nginxExe) {
    proxy.resetForm("formRef");
    loading.value = false;
    form.value.nginxExe = nginxExe;
    formVisible.value = true;
}
function editSubmit() {
    proxy.$refs.formRef.validate((valid) => {
        if (valid) {
            var params = "_fk=u&value=" + form.value.nginxExe;
            loading.value = true;
            proxy.request.post('/conf/setting/nginxexe', params).then((res) => {
                proxy.$modal.msgSuccess(res.data.msg);
                proxy.$refs['formRef'].resetFields();
                formVisible.value = false;
                loading.value = false;
                emit("callback", 1);
            }).catch((err) => {
                loading.value = false;
            });
        }
    });
}
defineExpose({
    show
})
</script>

<style scoped>

</style>

