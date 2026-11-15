import { CloseOutlined } from '@ant-design/icons';
import {Alert, Button, Card, Form, FormListFieldData, Input, Select, Space } from 'antd';
import file from "@/pages/Test/File";

interface Props {
    //父组件传过来的useRef<ProFormInstance>()用来拿表单实例、获取表单值
    formRef: any;
    //回显旧数据
    oldData: any;
}

export default (props: Props) => {
    const { formRef, oldData } = props;

    /**
     * 单个字段表单视图
     * @param field
     * @param remove
     */
    const singleFieldFormView = (
        field: FormListFieldData,
        remove?: (index: number | number[]) => void,
    ) => {
        return (
            //field.key，Form.List给每条数据生成的标识
            //此处key等于这个，是React要求的列表渲染标识
            <Space key={field.key}>
                {/*field.name，Form.List给当前这条分配的表单路径下标*/}
                {/*fieldName是对象属性名，与后端数据对应*/}
                <Form.Item label="输入路径" name={[field.name, 'inputPath']}>
                    <Input />
                </Form.Item>
                <Form.Item label="输出路径" name={[field.name, 'outputPath']}>
                    <Input />
                </Form.Item>
                <Form.Item label="类型" name={[field.name, 'type']}>
                    <Select
                      style={{ minWidth: 80 }}
                      options={[
                      {
                        value: "file",
                        label: "文件"
                      },
                      {
                        value: "dir",
                        label: "目录"
                      }
                    ]}/>
                </Form.Item>
                <Form.Item label="生成类型" name={[field.name, 'type']}>
                  <Select
                    style={{ minWidth: 80 }}
                    options={[
                    {
                      value: "static",
                      label: "静态"
                    },
                    {
                      value: "dynamic",
                      label: "动态"
                    }
                  ]}/>
                </Form.Item>
                <Form.Item label="条件" name={[field.name, 'condition']}>
                  <Input />
                </Form.Item>
                {/*只有remove存在才渲染这个删除按钮*/}
                {remove && (
                    <CloseOutlined
                        onClick={() => {
                            remove?.(field.name);
                        }}
                    />
                )}
            </Space>
        );
    };

    return (
      <>
        <Alert showIcon
               message='如果不需要使用"在线制作生成器"功能 ，可不填写。'
               type="warning" closable
               style={{
                 width: 520,
                 margin: '16px auto 24px',
               }} />
        <div style={{marginBottom: 24}}/>
        {/*//外层分步表单每一步都有一个name，表示这一步里面填的数据划分在这个name下面*/}
        {/*//此处name={['fileConfig', 'files']}，fileConfig就是对应上面哪个name*/}
        {/*//files是为下面的这些数据再起一个key，放在这个key下面*/}
        <Form.List name={['fileConfig', 'files']}>
          {/*(fields, { add, remove })是固定回调，第一个位置是传入这个封装的字段数组数据*/}
          {(fields, { add, remove }) => {
            return (
              <div style={{ display: 'flex', rowGap: 16, flexDirection: 'column' }}>
                {fields.map((field) => {
                  //**表单实时内存里的数据（用户已经在页面上输入、修改后的最新值，是动态的）
                  const fileConfig =
                    formRef?.current?.getFieldsValue()?.fileConfig ?? oldData?.fileConfig;
                  const groupKey = fileConfig.files?.[field.name]?.groupKey;

                  return (
                    <Card
                      size="small"
                      title={groupKey ? '分组' : '未分组字段'}
                      key={field.key}
                      extra={
                        <CloseOutlined
                          onClick={() => {
                            remove(field.name);
                          }}
                        />
                      }
                    >
                      {groupKey ? (
                        <Space>
                          <Form.Item label="分组key" name={[field.name, 'groupKey']}>
                            <Input />
                          </Form.Item>
                          <Form.Item label="组名" name={[field.name, 'groupName']}>
                            <Input />
                          </Form.Item>
                          <Form.Item label="条件" name={[field.name, 'condition']}>
                            <Input />
                          </Form.Item>
                        </Space>
                      ) : (
                        singleFieldFormView(field)
                      )}

                      {/* 组内字段 */}
                      {groupKey && (
                        <Form.Item label="组内字段">
                          <Form.List name={[field.name, 'files']}>
                            {(subFields, subOpt) => (
                              <div
                                style={{
                                  display: 'flex',
                                  flexDirection: 'column',
                                  rowGap: 16,
                                }}
                              >
                                {subFields.map((subField) =>
                                  singleFieldFormView(subField, subOpt.remove),
                                )}
                                <Button type="dashed" onClick={() => subOpt.add()} block>
                                  添加组内字段
                                </Button>
                              </div>
                            )}
                          </Form.List>
                        </Form.Item>
                      )}
                    </Card>
                  );
                })}

                <Button type="dashed" onClick={() => add()}>
                  添加字段
                </Button>
                <Button
                  type="dashed"
                  onClick={() =>
                    add({
                      groupName: '分组',
                      groupKey: 'groupKey',
                      type: 'group',
                    })
                  }
                >
                  添加分组
                </Button>
                <div style={{ marginBottom: 16 }} />
              </div>
            );
          }}
        </Form.List>
      </>
    );
};
